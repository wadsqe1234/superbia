package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * Development-only integration-server smoke probe for the black-hole interface menu service
 * handlers using a fake server player: menu gate, ownership claim, mode/access/filter/radius/bind/
 * unbind commands, InterfaceInfoPayload contents (including bindable channels and stale bindings),
 * filter additions by name/tag/carried item and removal, filter limit, non-owner rejection.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class InterfaceServiceRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/interface-service-probe");
    private InterfaceServiceRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-interface-service-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwner = UUID.nameUUIDFromBytes("superbia-interface-service-other".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelBId = UUID.randomUUID();
        UUID channelCId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        UUID missingChannel = UUID.randomUUID();
        BlockPos pos = new BlockPos(456, 140, 456);
        BlockState originalState = level.getBlockState(pos);
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        BlackholeInterfaceBlockEntity be = null;
        try {
            LOG.info("[interface-service-probe] interface service smoke begin at {}", pos);
            ChannelRecord channelA = data.createChannel(channelAId, "iface-chan", playerId);
            channelA.mode = AccessMode.PRIVATE;
            DriveLedger drive = data.getOrCreateDrive(driveId, null);
            if (!channelA.ledger.mount(0, drive)) {
                throw new AssertionError("interface probe channel mount failed");
            }
            ChannelRecord channelB = data.createChannel(channelBId, "other-private", otherOwner);
            channelB.mode = AccessMode.PRIVATE;
            ChannelRecord channelC = data.createChannel(channelCId, "iface-public", otherOwner);
            channelC.mode = AccessMode.PUBLIC;
            data.knownNames.put(playerId, "ProbeInterface");
            data.knownNames.put(otherOwner, "OtherOwner");

            GameProfile profile = new GameProfile(playerId, "ProbeInterface");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(458.5D, 140.5D, 458.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));

            level.setBlock(pos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity blockEntity)) {
                throw new AssertionError("interface block entity not created");
            }
            be = blockEntity;
            long packedPos = pos.asLong();
            drain(embedded);
            player.openMenu(be);
            List<Object> packets = drain(embedded);
            ClientboundOpenScreenPacket openPacket = lastPacket(packets, ClientboundOpenScreenPacket.class);
            BlackholeInterfaceMenu ifaceMenu = player.containerMenu instanceof BlackholeInterfaceMenu m ? m : null;
            passed = check(ifaceMenu != null && ifaceMenu.pos().equals(pos) && ifaceMenu.be() == be
                            && openPacket != null
                            && openPacket.getType() == InterfaceRegistrations.MENU.get()
                            && be.owner == null,
                    passed, "interface block placement and openMenu install a matching BlackholeInterfaceMenu for an ownerless block");

            StorageInterfaceService.sendInfo(player, be);
            packets = drain(embedded);
            InterfaceInfoPayload info = last(packets, InterfaceInfoPayload.class);
            boolean bindableOk = info != null && info.bindable().size() == 2;
            ChannelSummary aRow = null;
            ChannelSummary cRow = null;
            if (bindableOk) {
                for (ChannelSummary row : info.bindable()) {
                    if (channelAId.equals(row.id())) {
                        aRow = row;
                    } else if (channelCId.equals(row.id())) {
                        cRow = row;
                    }
                }
                bindableOk = aRow != null && cRow != null
                        && "iface-chan".equals(aRow.name())
                        && "ProbeInterface".equals(aRow.ownerName())
                        && !aRow.publicAccess() && aRow.canManage()
                        && aRow.installedDrives() == 1 && aRow.typeCapacity() == 2048
                        && "iface-public".equals(cRow.name())
                        && "OtherOwner".equals(cRow.ownerName())
                        && cRow.publicAccess() && !cRow.canManage()
                        && cRow.installedDrives() == 0 && cRow.typeCapacity() == 0;
            }
            passed = check(info != null && info.pos() == packedPos && !info.bound() && !info.stale()
                            && InterfaceInfoPayload.ZERO_UUID.equals(info.channelId())
                            && "".equals(info.channelName())
                            && info.mode() == BlackholeInterfaceBlockEntity.MODE_INSERT
                            && info.filterMode() == BlackholeInterfaceBlockEntity.FILTER_BLACKLIST
                            && !info.autoPickup()
                            && info.pickupRadius() == BlackholeInterfaceBlockEntity.DEFAULT_PICKUP_RADIUS
                            && info.filters().isEmpty() && info.tagFilters().isEmpty()
                            && info.tagIcons().isEmpty() && info.canConfigure() && bindableOk,
                    passed, "initial info payload reports defaults and lists only accessible bindable channels with drive facts");

            drain(embedded);
            StorageInterfaceService.handleSetMode(player, packedPos, BlackholeInterfaceBlockEntity.MODE_EXTRACT);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && be.mode == BlackholeInterfaceBlockEntity.MODE_EXTRACT
                            && playerId.equals(be.owner)
                            && info != null && info.mode() == BlackholeInterfaceBlockEntity.MODE_EXTRACT
                            && !info.autoPickup(),
                    passed, "SET_MODE EXTRACT claims ownership on an ownerless interface and reports the new mode");

            drain(embedded);
            StorageInterfaceService.handleSetMode(player, packedPos, 7);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.INVALID_REQUEST
                            && be.mode == BlackholeInterfaceBlockEntity.MODE_EXTRACT
                            && info != null && info.mode() == BlackholeInterfaceBlockEntity.MODE_EXTRACT,
                    passed, "an invalid mode value is rejected with INVALID_REQUEST while the info is resent");

            drain(embedded);
            StorageInterfaceService.handleSetAutoPickup(player, packedPos, true);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.INVALID_REQUEST && !be.autoPickup,
                    passed, "enabling auto-pickup while in EXTRACT mode is rejected");

            drain(embedded);
            StorageInterfaceService.handleSetMode(player, packedPos, BlackholeInterfaceBlockEntity.MODE_INSERT);
            List<Object> modePackets = drain(embedded);
            StorageInterfaceService.handleSetAutoPickup(player, packedPos, true);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(modePackets) == StorageFeedback.OK
                            && feedback(packets) == StorageFeedback.OK
                            && be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT && be.autoPickup
                            && info != null && info.mode() == BlackholeInterfaceBlockEntity.MODE_INSERT && info.autoPickup(),
                    passed, "switching back to INSERT then enabling auto-pickup succeeds and is reported in info");

            drain(embedded);
            StorageInterfaceService.handleSetPickupRadius(player, packedPos, 3);
            List<Object> radiusPackets = drain(embedded);
            StorageInterfaceService.handleSetPickupRadius(player, packedPos, 0);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(radiusPackets) == StorageFeedback.OK
                            && feedback(packets) == StorageFeedback.INVALID_REQUEST
                            && be.pickupRadius == 3 && info != null && info.pickupRadius() == 3,
                    passed, "pickup radius accepts 3 and rejects 0, keeping the stored radius");

            drain(embedded);
            StorageInterfaceService.handleSetFilterMode(player, packedPos,
                    BlackholeInterfaceBlockEntity.FILTER_WHITELIST);
            List<Object> filterModePackets = drain(embedded);
            StorageInterfaceService.handleSetFilterMode(player, packedPos, 9);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(filterModePackets) == StorageFeedback.OK
                            && feedback(packets) == StorageFeedback.INVALID_REQUEST
                            && be.filterMode == BlackholeInterfaceBlockEntity.FILTER_WHITELIST
                            && info != null
                            && info.filterMode() == BlackholeInterfaceBlockEntity.FILTER_WHITELIST,
                    passed, "filter mode switches to whitelist and rejects an invalid value");

            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelBId);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.NO_ACCESS
                            && be.boundChannel == null && be.boundBy == null
                            && info != null && !info.bound() && !info.stale()
                            && info.bindable().size() == 2,
                    passed, "binding to an inaccessible private channel reports NO_ACCESS and keeps the interface unbound");

            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelAId);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && channelAId.equals(be.boundChannel)
                            && "iface-chan".equals(be.boundChannelName)
                            && playerId.equals(be.boundBy) && be.lastBindingActive
                            && info != null && info.bound() && !info.stale()
                            && channelAId.equals(info.channelId())
                            && "iface-chan".equals(info.channelName())
                            && info.bindable().isEmpty(),
                    passed, "binding to an owned channel stores the binding and sends active info without bindable candidates");

            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelCId);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.ALREADY_BOUND
                            && channelAId.equals(be.boundChannel) && be.lastBindingActive
                            && info != null && channelAId.equals(info.channelId()),
                    passed, "binding again while an active binding exists reports ALREADY_BOUND and keeps the first binding");

            drain(embedded);
            StorageInterfaceService.handleUnbind(player, packedPos);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            StorageInterfaceService.handleUnbind(player, packedPos);
            List<Object> secondUnbind = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && be.boundChannel == null && be.boundBy == null
                            && "".equals(be.boundChannelName) && !be.lastBindingActive
                            && info != null && !info.bound() && !info.stale()
                            && InterfaceInfoPayload.ZERO_UUID.equals(info.channelId())
                            && "".equals(info.channelName()) && info.bindable().size() == 2
                            && feedback(secondUnbind) == StorageFeedback.NOT_BOUND,
                    passed, "unbind clears the binding and refills candidates; a second unbind reports NOT_BOUND");

            be.boundChannel = missingChannel;
            be.boundChannelName = "ghost";
            be.boundBy = playerId;
            be.lastBindingActive = true;
            drain(embedded);
            StorageInterfaceService.sendInfo(player, be);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            boolean staleInfoOk = info != null && !info.bound() && info.stale()
                    && missingChannel.equals(info.channelId()) && "ghost".equals(info.channelName())
                    && info.canConfigure() && info.bindable().size() == 2;
            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelAId);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(staleInfoOk && feedback(packets) == StorageFeedback.OK
                            && channelAId.equals(be.boundChannel)
                            && info != null && info.bound() && !info.stale()
                            && channelAId.equals(info.channelId()),
                    passed, "a binding to a missing channel reports stale info and can be rebound to an accessible channel");

            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "diamond");
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            boolean namedFilterOk = feedback(packets) == StorageFeedback.OK
                    && be.filters.size() == 1 && be.tagFilters.isEmpty()
                    && be.filters.get(0).is(Items.DIAMOND) && be.filters.get(0).getCount() == 1
                    && info != null && info.filters().size() == 1
                    && info.filters().get(0).is(Items.DIAMOND)
                    && info.filters().get(0).getCount() == 1;
            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "minecraft:diamond");
            packets = drain(embedded);
            passed = check(namedFilterOk && feedback(packets) == StorageFeedback.ALREADY_WHITELISTED
                            && be.filters.size() == 1,
                    passed, "adding a filter by bare item name canonicalises to count 1 and a duplicate name is rejected");

            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "  #minecraft:logs  ");
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            boolean tagOk = feedback(packets) == StorageFeedback.OK
                    && be.tagFilters.size() == 1 && "item:minecraft:logs".equals(be.tagFilters.get(0))
                    && info != null && info.tagFilters().size() == 1
                    && "item:minecraft:logs".equals(info.tagFilters().get(0))
                    && info.tagIcons().size() == 1 && !info.tagIcons().get(0).isEmpty()
                    && info.tagIcons().get(0).getCount() == 1;
            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "#minecraft:logs");
            packets = drain(embedded);
            passed = check(tagOk && feedback(packets) == StorageFeedback.ALREADY_WHITELISTED
                            && be.tagFilters.size() == 1,
                    passed, "a #tag filter resolves to an item tag entry with an icon and duplicate tag entries are rejected");

            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "not_a_real_item_xyz");
            List<Object> badItemPackets = drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "");
            List<Object> emptyNamePackets = drain(embedded);
            passed = check(feedback(badItemPackets) == StorageFeedback.ITEM_NOT_FOUND
                            && feedback(emptyNamePackets) == StorageFeedback.ITEM_NOT_FOUND
                            && be.filters.size() == 1 && be.tagFilters.size() == 1,
                    passed, "unknown and empty filter names report ITEM_NOT_FOUND without changing filters");

            ifaceMenu.setCarried(new ItemStack(Items.IRON_INGOT, 5));
            drain(embedded);
            StorageInterfaceService.handleFilterAdd(player, packedPos);
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && ifaceMenu.getCarried().is(Items.IRON_INGOT)
                            && ifaceMenu.getCarried().getCount() == 5
                            && be.filters.size() == 2
                            && be.filters.get(0).is(Items.DIAMOND) && be.filters.get(1).is(Items.IRON_INGOT)
                            && be.filters.get(1).getCount() == 1
                            && info != null && info.filters().size() == 2
                            && info.tagFilters().size() == 1,
                    passed, "carried-item filter add canonicalises a count-1 copy without consuming the cursor stack");

            drain(embedded);
            StorageInterfaceService.handleFilterRemove(player, packedPos, 0);
            List<Object> removeIndex0 = drain(embedded);
            StorageInterfaceService.handleFilterRemove(player, packedPos, 1);
            packets = drain(embedded);
            StorageInterfaceService.handleFilterRemove(player, packedPos, 99);
            List<Object> removeInvalid = drain(embedded);
            passed = check(feedback(removeIndex0) == StorageFeedback.OK
                            && feedback(packets) == StorageFeedback.OK
                            && feedback(removeInvalid) == StorageFeedback.INVALID_REQUEST
                            && be.filters.size() == 1 && be.filters.get(0).is(Items.IRON_INGOT)
                            && be.tagFilters.isEmpty(),
                    passed, "filter removal walks item filters then tag filters by combined index and rejects an out-of-range index");

            be.filters.clear();
            for (int i = 0; i < BlackholeInterfaceBlockEntity.FILTER_LIMIT; i++) {
                be.filters.add(new ItemStack(Items.STICK));
            }
            drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "stone");
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.WHITELIST_FULL
                            && be.filters.size() == BlackholeInterfaceBlockEntity.FILTER_LIMIT
                            && be.filters.get(0).is(Items.STICK),
                    passed, "adding a new filter when the 27-entry filter limit is full reports WHITELIST_FULL");

            be.owner = otherOwner;
            drain(embedded);
            StorageInterfaceService.handleSetMode(player, packedPos, BlackholeInterfaceBlockEntity.MODE_EXTRACT);
            List<Object> nonOwnerMode = drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelCId);
            List<Object> nonOwnerBind = drain(embedded);
            StorageInterfaceService.handleFilterAddByName(player, packedPos, "stone");
            packets = drain(embedded);
            info = last(packets, InterfaceInfoPayload.class);
            passed = check(feedback(nonOwnerMode) == StorageFeedback.NOT_OWNER
                            && feedback(nonOwnerBind) == StorageFeedback.NOT_OWNER
                            && feedback(packets) == StorageFeedback.NOT_OWNER
                            && be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT
                            && channelAId.equals(be.boundChannel)
                            && be.filters.size() == BlackholeInterfaceBlockEntity.FILTER_LIMIT
                            && info != null && !info.canConfigure() && info.bindable().isEmpty(),
                    passed, "a non-owner cannot change mode, bind or add a filter and receives info with canConfigure false");

            player.doCloseContainer();
            drain(embedded);
            StorageInterfaceService.handleSetMode(player, packedPos, BlackholeInterfaceBlockEntity.MODE_EXTRACT);
            packets = drain(embedded);
            passed = check(packets.isEmpty() && be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT,
                    passed, "after the menu is closed the configuration handlers are ignored without packets or state changes");

            LOG.info("[interface-service-probe] interface service smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[interface-service-probe] interface service smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    if (player.containerMenu instanceof BlackholeInterfaceMenu) {
                        player.doCloseContainer();
                    }
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                level.setBlock(pos, originalState, 3);
                data.channels.remove(channelAId);
                data.channels.remove(channelBId);
                data.channels.remove(channelCId);
                data.drives.remove(driveId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[interface-service-probe] interface service smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[interface-service-probe] interface service smoke cleanup FAILED", cleanupFailure);
            }
        }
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

    private static <T> T last(List<Object> packets, Class<T> type) {
        T found = null;
        return scan(packets, type, found);
    }

    private static <T> T scan(List<Object> packets, Class<T> type, T found) {
        T result = found;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                result = type.cast(custom.payload());
            }
        }
        return result;
    }

    private static <T> T lastPacket(List<Object> packets, Class<T> type) {
        T found = null;
        for (Object packet : packets) {
            if (type.isInstance(packet)) {
                found = type.cast(packet);
            }
        }
        return found;
    }

    private static StorageFeedback feedback(List<Object> packets) {
        StorageFeedbackPayload payload = last(packets, StorageFeedbackPayload.class);
        return payload == null ? null : StorageFeedback.fromOrdinal(payload.code());
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[interface-service-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
