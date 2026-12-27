package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ArrayDriveSlot;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.ChannelSummary;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the failure branches of placing a carried
 * drive-array item whose {@code ARRAY_CHANNEL} transport component cannot be restored (complements
 * {@code ArrayBreakPlaceRoundTripRuntimeProbe}, which covers the successful restore):
 * <ul>
 *   <li>the carried channel belongs to another player: no binding is attempted and the new array
 *       stays unbound while its physical drive is still claimed;</li>
 *   <li>the carried channel is already bound to another array: the new array stays unbound, the
 *       existing binding and its mounted ledger are untouched and the new array's drive is not
 *       mounted anywhere;</li>
 *   <li>the carried channel is free and owned, but {@code mountChannel} fails (the channel ledger
 *       already has a drive in the same slot): the binding rolls back atomically, the channel ledger
 *       keeps its own drive, the new array's drive stays claimed in its slot, and the array is
 *       reported as unbound;</li>
 *   <li>the carried channel no longer exists: the array stays unbound without error;</li>
 * </ul>
 * In every case the three transport components are still stripped from the placed stack, the new
 * array is initialised and registered, and the BayInfoPayload sent to the placing player is the
 * unbound zero shape listing only the viewer's accessible free channels as bindable.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArrayPlacedCarryFailureRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/array-carry-failure-probe");
    private ArrayPlacedCarryFailureRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-array-carry-failure-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwnerId = UUID.nameUUIDFromBytes("superbia-array-carry-failure-other".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelBId = UUID.randomUUID();
        UUID channelCId = UUID.randomUUID();
        UUID missingChannelId = UUID.randomUUID();
        UUID otherArrayId = UUID.randomUUID();
        UUID ledgerBId = UUID.randomUUID();
        UUID ledgerCId = UUID.randomUUID();
        UUID idD1 = UUID.randomUUID();
        UUID idD2 = UUID.randomUUID();
        UUID idD3 = UUID.randomUUID();
        UUID idD4 = UUID.randomUUID();
        List<UUID> createdDriveIds = new ArrayList<>(List.of(idD1, idD2, idD3, idD4, ledgerBId, ledgerCId));
        BlockState[] originals = new BlockState[4];
        BlockPos[] positions = {
                new BlockPos(544, 140, 544), new BlockPos(548, 140, 544),
                new BlockPos(552, 140, 544), new BlockPos(556, 140, 544)};
        List<Placement> placements = new ArrayList<>();
        EmbeddedChannel embedded = null;
        ServerPlayer player = null;
        int passed = 0;
        try {
            LOG.info("[array-carry-failure-probe] array placed carried-channel failure smoke begin");
            for (int i = 0; i < positions.length; i++) {
                originals[i] = level.getBlockState(positions[i]);
            }
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            int stoneId = data.types.intern(new ItemStack(Items.STONE));
            data.knownNames.put(playerId, "ProbeCarryFail");
            data.knownNames.put(otherOwnerId, "CarryOther");

            ChannelRecord channelA = data.createChannel(channelAId, "foreign-chan", otherOwnerId);
            ChannelRecord channelB = data.createChannel(channelBId, "busy-chan", playerId);
            DriveLedger ledgerB = data.getOrCreateDrive(ledgerBId, null);
            ledgerB.add(stoneId, 5L);
            boolean bMounted = channelB.ledger.mount(0, ledgerB);
            channelB.boundArray = otherArrayId;
            ChannelRecord channelC = data.createChannel(channelCId, "crowded-chan", playerId);
            DriveLedger ledgerC = data.getOrCreateDrive(ledgerCId, null);
            ledgerC.add(goldId, 7L);
            boolean cMounted = channelC.ledger.mount(0, ledgerC);
            passed = check(bMounted && cMounted && channelA.boundArray == null
                            && channelA.ledger.driveCount() == 0
                            && otherArrayId.equals(channelB.boundArray)
                            && channelB.ledger.driveCount() == 1 && channelB.ledger.driveAt(0) == ledgerB
                            && channelB.ledger.totalCount() == 5L && channelB.ledger.revision() == 1L
                            && channelC.boundArray == null
                            && channelC.ledger.driveCount() == 1 && channelC.ledger.driveAt(0) == ledgerC
                            && channelC.ledger.totalCount() == 7L && channelC.ledger.revision() == 1L,
                    passed, "fixture: foreign channel free and empty, a player-owned channel already bound to another array with its own 5-stone drive, and a free player-owned channel already holding its own 7-gold drive in ledger slot 0");

            GameProfile profile = new GameProfile(playerId, "ProbeCarryFail");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(positions[0].getX() + 0.5D, positions[0].getY() + 1.0D, positions[0].getZ() + 0.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            drain(embedded);

            // ---------- A: carried channel belongs to another player ----------
            Placement a = placeCarried(level, player, manager, positions[0], channelAId, "foreign-chan", idD1, embedded);
            placements.add(a);
            passed = check(isUnboundZeroInfo(a.bayInfo) && bindableIds(a.bayInfo).contains(channelCId)
                            && !bindableIds(a.bayInfo).contains(channelAId)
                            && !bindableIds(a.bayInfo).contains(channelBId)
                            && allBindableOwnedByViewer(a.bayInfo)
                            && a.be.initialized && !a.be.broken && manager.loadedArrays().get(a.be.arrayId) == a.be
                            && a.be.boundChannel == null && idD1.equals(driveIdOf(a.be.drives.get(0)))
                            && a.be.arrayId.equals(data.driveMounts.get(idD1)) && data.findDrive(idD1) != null
                            && channelA.boundArray == null && channelA.ledger.driveCount() == 0
                            && channelA.ledger.totalCount() == 0L
                            && transportStripped(a.stack),
                    passed, "placing a stack whose carried channel belongs to another player leaves the new array unbound: its drive is claimed and its own ledger created but nothing is mounted, the foreign channel is untouched, transport components are stripped, and BayInfo is the unbound zero shape listing only the viewer's owned free channel");

            // ---------- B: carried channel already bound to another array ----------
            Placement b = placeCarried(level, player, manager, positions[1], channelBId, "busy-chan", idD2, embedded);
            placements.add(b);
            passed = check(isUnboundZeroInfo(b.bayInfo) && bindableIds(b.bayInfo).contains(channelCId)
                            && !bindableIds(b.bayInfo).contains(channelBId)
                            && !bindableIds(b.bayInfo).contains(channelAId)
                            && allBindableOwnedByViewer(b.bayInfo)
                            && b.be.initialized && manager.loadedArrays().get(b.be.arrayId) == b.be
                            && b.be.boundChannel == null
                            && idD2.equals(driveIdOf(b.be.drives.get(0))) && b.be.drives.get(0).getCount() == 1
                            && b.be.arrayId.equals(data.driveMounts.get(idD2))
                            && data.findDrive(idD2) != null && data.findDrive(idD2).totalCount() == 0L
                            && otherArrayId.equals(channelB.boundArray)
                            && channelB.ledger.driveCount() == 1 && channelB.ledger.driveAt(0) == ledgerB
                            && channelB.ledger.totalCount() == 5L && channelB.ledger.revision() == 1L
                            && transportStripped(b.stack),
                    passed, "placing a stack whose carried channel is already bound to another array leaves the new array unbound and never touches that channel's binding or its 5-stone ledger; the new drive is claimed locally, transport components are stripped and BayInfo excludes the busy channel");

            // ---------- C: free owned channel whose ledger slot collides with the array's carried drive ----------
            Placement c = placeCarried(level, player, manager, positions[2], channelCId, "crowded-chan", idD3, embedded);
            placements.add(c);
            passed = check(isUnboundZeroInfo(c.bayInfo) && bindableIds(c.bayInfo).contains(channelCId)
                            && !bindableIds(c.bayInfo).contains(channelAId)
                            && !bindableIds(c.bayInfo).contains(channelBId)
                            && allBindableOwnedByViewer(c.bayInfo)
                            && c.be.initialized && manager.loadedArrays().get(c.be.arrayId) == c.be
                            && c.be.boundChannel == null && channelC.boundArray == null
                            && channelC.ledger.driveCount() == 1 && channelC.ledger.driveAt(0) == ledgerC
                            && channelC.ledger.totalCount() == 7L && channelC.ledger.revision() == 1L
                            && ledgerC.get(goldId) == 7L
                            && idD3.equals(driveIdOf(c.be.drives.get(0)))
                            && c.be.arrayId.equals(data.driveMounts.get(idD3))
                            && data.findDrive(idD3) != null && data.findDrive(idD3).totalCount() == 0L
                            && transportStripped(c.stack),
                    passed, "when the free owned channel's ledger already holds its own drive in slot 0 the restore fails atomically as DRIVE_OCCUPIED: the new array stays unbound, the channel keeps its 7-gold drive and revision 1, the new drive remains claimed locally, transport components are stripped and the still-free channel is listed as bindable");

            // ---------- D: carried channel no longer exists ----------
            Placement d = placeCarried(level, player, manager, positions[3], missingChannelId, "ghost-chan", idD4, embedded);
            placements.add(d);
            passed = check(isUnboundZeroInfo(d.bayInfo) && bindableIds(d.bayInfo).contains(channelCId)
                            && !bindableIds(d.bayInfo).contains(missingChannelId)
                            && !bindableIds(d.bayInfo).contains(channelAId)
                            && !bindableIds(d.bayInfo).contains(channelBId)
                            && allBindableOwnedByViewer(d.bayInfo)
                            && d.be.initialized && !d.be.broken && manager.loadedArrays().get(d.be.arrayId) == d.be
                            && d.be.boundChannel == null
                            && idD4.equals(driveIdOf(d.be.drives.get(0))) && d.be.drives.get(0).getCount() == 1
                            && d.be.arrayId.equals(data.driveMounts.get(idD4))
                            && data.findDrive(idD4) != null && data.findDrive(idD4).totalCount() == 0L
                            && data.findChannel(missingChannelId) == null
                            && transportStripped(d.stack),
                    passed, "placing a stack whose carried channel no longer exists leaves the new array unbound without creating anything for the missing id, claims its drive locally, strips transport components and lists only the viewer's owned free channel as bindable");

            LOG.info("[array-carry-failure-probe] array placed carried-channel failure smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[array-carry-failure-probe] array placed carried-channel failure smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                for (Placement placement : placements) {
                    if (placement.be != null) {
                        manager.onArrayBroken(placement.be);
                    }
                }
                for (int i = 0; i < positions.length; i++) {
                    level.setBlock(positions[i], originals[i] == null ? Blocks.AIR.defaultBlockState() : originals[i], 3);
                }
                data.channels.remove(channelAId);
                data.channels.remove(channelBId);
                data.channels.remove(channelCId);
                for (UUID driveId : createdDriveIds) {
                    data.drives.remove(driveId);
                    data.driveMounts.remove(driveId);
                }
                for (Placement placement : placements) {
                    if (placement.be != null && placement.be.arrayId != null) {
                        UUID cleanupArrayId = placement.be.arrayId;
                        data.driveMounts.values().removeIf(cleanupArrayId::equals);
                        manager.loadedArrays().remove(cleanupArrayId, placement.be);
                    }
                }
                data.driveMounts.values().removeIf(otherArrayId::equals);
                removePlayerListCache(server, playerId);
                if (embedded != null) {
                    embedded.close();
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[array-carry-failure-probe] array placed carried-channel failure smoke cleanup complete (placements={})",
                        placements.size());
            } catch (Throwable cleanupFailure) {
                LOG.error("[array-carry-failure-probe] array placed carried-channel failure smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static Placement placeCarried(ServerLevel level, ServerPlayer player, StorageManager manager,
                                          BlockPos pos, UUID channelId, String channelName, UUID driveId,
                                          EmbeddedChannel embedded) {
        level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be)) {
            throw new AssertionError("array block entity not created at " + pos);
        }
        ItemStack carried = new ItemStack(DriveArrayRegistrations.ITEM.get());
        carried.set(ModDataComponents.ARRAY_DRIVES.get(), new ArrayDriveContents(
                List.of(new ArrayDriveSlot(0, driveWithId(driveId)))));
        carried.set(ModDataComponents.ARRAY_CHANNEL.get(), channelId);
        carried.set(ModDataComponents.ARRAY_CHANNEL_NAME.get(), channelName);
        be.applyComponentsFromItemStack(carried);
        DriveArrayRegistrations.BLOCK.get().setPlacedBy(level, pos, level.getBlockState(pos), player, carried);
        List<Object> packets = drain(embedded);
        BayInfoPayload bayInfo = null;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof BayInfoPayload info) {
                bayInfo = info;
            }
        }
        return new Placement(be, carried, bayInfo);
    }

    private static final class Placement {
        final DriveArrayBlockEntity be;
        final ItemStack stack;
        final BayInfoPayload bayInfo;

        private Placement(DriveArrayBlockEntity be, ItemStack stack, BayInfoPayload bayInfo) {
            this.be = be;
            this.stack = stack;
            this.bayInfo = bayInfo;
        }
    }

    private static ItemStack driveWithId(UUID id) {
        ItemStack stack = new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
        stack.set(ModDataComponents.DRIVE_ID.get(), id);
        return stack;
    }

    private static UUID driveIdOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.get(ModDataComponents.DRIVE_ID.get());
    }

    private static boolean transportStripped(ItemStack stack) {
        return !stack.has(ModDataComponents.ARRAY_DRIVES.get())
                && !stack.has(ModDataComponents.ARRAY_CHANNEL.get())
                && !stack.has(ModDataComponents.ARRAY_CHANNEL_NAME.get());
    }

    private static boolean isUnboundZeroInfo(BayInfoPayload info) {
        return info != null && !info.bound() && info.channelId().equals(new UUID(0L, 0L))
                && info.channelName().isEmpty() && info.ownerName().isEmpty()
                && !info.owner() && !info.publicAccess()
                && info.installedDrives() == 0 && info.typeCapacity() == 0
                && info.typeCount() == 0 && info.totalCount() == 0L;
    }

    private static List<UUID> bindableIds(BayInfoPayload info) {
        List<UUID> ids = new ArrayList<>();
        if (info != null) {
            for (ChannelSummary row : info.bindable()) {
                ids.add(row.id());
            }
        }
        return ids;
    }

    private static boolean allBindableOwnedByViewer(BayInfoPayload info) {
        if (info == null) {
            return false;
        }
        for (ChannelSummary row : info.bindable()) {
            if (!row.canManage()) {
                return false;
            }
        }
        return true;
    }

    private static void removePlayerListCache(MinecraftServer server, UUID playerId) {
        PlayerList playerList = server.getPlayerList();
        for (String fieldName : new String[]{"stats", "advancements"}) {
            try {
                Field field = PlayerList.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                if (field.get(playerList) instanceof Map<?, ?> map) {
                    map.remove(playerId);
                }
            } catch (ReflectiveOperationException ignored) {
                // Dev-only hygiene.
            }
        }
    }

    private static List<Object> drain(EmbeddedChannel channel) {
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add(message);
        }
        return packets;
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[array-carry-failure-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
