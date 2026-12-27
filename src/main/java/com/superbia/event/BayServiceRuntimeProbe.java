package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.menu.DriveArrayMenu;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.ChannelSummary;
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
 * Development-only integration-server smoke probe for the drive-array bay service using a fake
 * server player and a real DriveArrayMenu: bay info payloads and bindable candidates, menu-gated
 * create/bind/unbind handlers, channel ownership and state validation, drive slot write/removal
 * across unbind/rebind, permission checks, stale local bindings, broken arrays and closed-menu
 * no-op behavior. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayServiceRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-service-probe");
    private BayServiceRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bay-service-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwner = UUID.nameUUIDFromBytes("superbia-bay-service-other".getBytes(StandardCharsets.UTF_8));
        BlockPos pos = new BlockPos(462, 140, 456);
        BlockState originalState = level.getBlockState(pos);
        List<UUID> testChannels = new ArrayList<>();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        DriveArrayBlockEntity be = null;
        UUID driveId = null;
        try {
            LOG.info("[bay-service-probe] bay service smoke begin at {}", pos);
            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity arrayBe)) {
                throw new AssertionError("array BE not created");
            }
            be = arrayBe;
            UUID arrayId = be.arrayId;
            long packedPos = pos.asLong();
            ChannelRecord chFree = data.createChannel(UUID.randomUUID(), "free-chan", playerId);
            testChannels.add(chFree.id);
            ChannelRecord chInUse = data.createChannel(UUID.randomUUID(), "in-use-chan", playerId);
            chInUse.boundArray = UUID.randomUUID();
            testChannels.add(chInUse.id);
            ChannelRecord chOther = data.createChannel(UUID.randomUUID(), "other-chan", otherOwner);
            testChannels.add(chOther.id);
            ChannelRecord chOtherPublic = data.createChannel(UUID.randomUUID(), "other-public", otherOwner);
            chOtherPublic.mode = AccessMode.PUBLIC;
            testChannels.add(chOtherPublic.id);
            ChannelRecord chOtherBound = data.createChannel(UUID.randomUUID(), "other-bound", otherOwner);
            chOtherBound.boundArray = arrayId;
            testChannels.add(chOtherBound.id);
            data.knownNames.put(playerId, "ProbeBay");
            data.knownNames.put(otherOwner, "OtherOwner");

            GameProfile profile = new GameProfile(playerId, "ProbeBay");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(464.5D, 140.5D, 456.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            drain(embedded);
            player.openMenu(be);
            List<Object> packets = drain(embedded);
            DriveArrayMenu bayMenu = player.containerMenu instanceof DriveArrayMenu m ? m : null;
            ClientboundOpenScreenPacket openPacket = lastPacket(packets, ClientboundOpenScreenPacket.class);
            passed = check(bayMenu != null && bayMenu.pos().equals(pos) && bayMenu.be() == be
                            && openPacket != null
                            && openPacket.getType() == DriveArrayRegistrations.MENU.get(),
                    passed, "drive array placement and openMenu install a matching DriveArrayMenu");

            StorageBayService.sendBayInfo(player, be);
            packets = drain(embedded);
            BayInfoPayload info = last(packets, BayInfoPayload.class);
            boolean initBindableOk = info != null && info.bindable().size() == 1
                    && chFree.id.equals(info.bindable().get(0).id());
            if (initBindableOk) {
                ChannelSummary row = info.bindable().get(0);
                initBindableOk = "free-chan".equals(row.name())
                        && playerId.equals(row.ownerId())
                        && "ProbeBay".equals(row.ownerName())
                        && !row.publicAccess() && row.canManage() && !row.bound()
                        && row.installedDrives() == 0 && row.typeCapacity() == 0
                        && row.typeCount() == 0 && row.totalCount() == 0L;
            }
            passed = check(info != null && info.pos() == packedPos && !info.bound()
                            && StorageBayService.ZERO_UUID.equals(info.channelId())
                            && "".equals(info.channelName()) && "".equals(info.ownerName())
                            && !info.owner() && !info.publicAccess()
                            && info.installedDrives() == 0 && info.typeCapacity() == 0
                            && info.typeCount() == 0 && info.totalCount() == 0L
                            && initBindableOk && StorageBayService.canModifyDrives(player, be),
                    passed, "unbound bay info reports zeros and lists only the viewer's unbound owned channels; unbound drives are modifiable");

            drain(embedded);
            StorageBayService.handleCreateChannel(player, packedPos, "  new-bay  ");
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            ChannelRecord newBay = null;
            for (ChannelRecord record : data.channels.values()) {
                if ("new-bay".equals(record.name)) {
                    newBay = record;
                }
            }
            if (newBay != null) {
                testChannels.add(newBay.id);
            }
            passed = check(feedback(packets) == StorageFeedback.OK && newBay != null
                            && playerId.equals(newBay.owner) && arrayId.equals(newBay.boundArray)
                            && newBay.id.equals(be.boundChannel)
                            && info != null && info.bound() && newBay.id.equals(info.channelId())
                            && "new-bay".equals(info.channelName())
                            && "ProbeBay".equals(info.ownerName())
                            && info.owner() && !info.publicAccess()
                            && info.installedDrives() == 0 && info.typeCapacity() == 0
                            && info.typeCount() == 0 && info.totalCount() == 0L
                            && info.bindable().isEmpty(),
                    passed, "create channel trims the name, claims ownership and binds the new channel to the array with active bay info");
            if (newBay == null) {
                throw new AssertionError("new-bay channel missing");
            }
            UUID newBayId = newBay.id;

            int channelsBefore = data.channels.size();
            drain(embedded);
            StorageBayService.handleCreateChannel(player, packedPos, "another");
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.ALREADY_BOUND
                            && data.channels.size() == channelsBefore
                            && newBayId.equals(be.boundChannel)
                            && info != null && info.bound() && newBayId.equals(info.channelId()),
                    passed, "creating a channel while bound returns ALREADY_BOUND, creates nothing and resends bound bay info");

            drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, chFree.id);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.ALREADY_BOUND
                            && newBayId.equals(be.boundChannel)
                            && last(packets, BayInfoPayload.class) == null,
                    passed, "binding another channel while bound returns ALREADY_BOUND without a bay info packet");

            drain(embedded);
            StorageBayService.handleUnbindChannel(player, packedPos);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            boolean unbindBindableOk = info != null && info.bindable().size() == 2;
            if (unbindBindableOk) {
                boolean sawFree = false;
                boolean sawNew = false;
                for (ChannelSummary row : info.bindable()) {
                    if (chFree.id.equals(row.id())) {
                        sawFree = true;
                    } else if (newBayId.equals(row.id())) {
                        sawNew = true;
                    }
                }
                unbindBindableOk = sawFree && sawNew;
            }
            passed = check(feedback(packets) == StorageFeedback.OK
                            && be.boundChannel == null && newBay.boundArray == null
                            && newBay.metaRevision == 2L
                            && info != null && !info.bound()
                            && StorageBayService.ZERO_UUID.equals(info.channelId())
                            && "".equals(info.channelName()) && unbindBindableOk,
                    passed, "unbind clears both sides, bumps channel meta revision and refills bindable candidates");

            drain(embedded);
            StorageBayService.handleUnbindChannel(player, packedPos);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.NOT_BOUND && be.boundChannel == null
                            && last(packets, BayInfoPayload.class) == null,
                    passed, "unbinding an unbound array reports NOT_BOUND without resending bay info");

            drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, chInUse.id);
            List<Object> inUsePackets = drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, chOther.id);
            List<Object> notOwnerPackets = drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, UUID.randomUUID());
            List<Object> missingPackets = drain(embedded);
            passed = check(feedback(inUsePackets) == StorageFeedback.CHANNEL_IN_USE
                            && feedback(notOwnerPackets) == StorageFeedback.NOT_OWNER
                            && feedback(missingPackets) == StorageFeedback.CHANNEL_NOT_FOUND
                            && be.boundChannel == null && chFree.boundArray == null
                            && chOther.boundArray == null,
                    passed, "bind rejects a channel in use, a channel owned by someone else and a missing channel");

            drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, chFree.id);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && chFree.id.equals(be.boundChannel)
                            && arrayId.equals(chFree.boundArray)
                            && info != null && info.bound() && chFree.id.equals(info.channelId())
                            && "free-chan".equals(info.channelName())
                            && "ProbeBay".equals(info.ownerName())
                            && info.owner() && !info.publicAccess()
                            && info.installedDrives() == 0 && info.typeCapacity() == 0
                            && info.bindable().isEmpty()
                            && StorageBayService.canModifyDrives(player, be),
                    passed, "binding an owned free channel activates the array and its owner may modify drives");

            StorageFeedback slotWrite = StorageBayService.trySetBaySlot(be, 2,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveId = be.drives.get(2).get(ModDataComponents.DRIVE_ID.get());
            drain(embedded);
            StorageBayService.sendBayInfo(player, be);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(slotWrite == StorageFeedback.OK && driveId != null
                            && chFree.ledger.driveAt(2) != null
                            && driveId.equals(chFree.ledger.driveAt(2).id())
                            && arrayId.equals(data.driveMounts.get(driveId))
                            && info != null && info.bound()
                            && info.installedDrives() == 1 && info.typeCapacity() == 2048
                            && info.typeCount() == 0 && info.totalCount() == 0L,
                    passed, "a drive written into slot 2 while bound mounts into the channel ledger and bay info reports 1 drive / 2048 capacity");

            drain(embedded);
            StorageBayService.handleUnbindChannel(player, packedPos);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && be.boundChannel == null && chFree.boundArray == null
                            && chFree.ledger.driveCount() == 0
                            && !be.drives.get(2).isEmpty()
                            && driveId.equals(be.drives.get(2).get(ModDataComponents.DRIVE_ID.get()))
                            && arrayId.equals(data.driveMounts.get(driveId))
                            && info != null && !info.bound() && info.installedDrives() == 0
                            && info.bindable().size() == 2,
                    passed, "unbinding unmounts the ledger but leaves the physical drive stack and its array claim in place");

            drain(embedded);
            StorageBayService.handleBindChannel(player, packedPos, newBayId);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(feedback(packets) == StorageFeedback.OK
                            && newBayId.equals(be.boundChannel) && arrayId.equals(newBay.boundArray)
                            && newBay.ledger.driveAt(2) != null
                            && driveId.equals(newBay.ledger.driveAt(2).id())
                            && info != null && info.bound() && info.installedDrives() == 1
                            && info.typeCapacity() == 2048,
                    passed, "rebinding to another owned channel remounts the physical slot-2 drive into the new channel ledger");

            drain(embedded);
            StorageBayService.handleUnbindChannel(player, packedPos);
            drain(embedded);
            StorageFeedback slotRemoved = StorageBayService.trySetBaySlot(be, 2, ItemStack.EMPTY);
            StorageBayService.sendBayInfo(player, be);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            passed = check(slotRemoved == StorageFeedback.OK && be.drives.get(2).isEmpty()
                            && !data.driveMounts.containsKey(driveId) && driveId != null
                            && info != null && !info.bound() && info.installedDrives() == 0,
                    passed, "removing the drive slot while unbound clears the stack, releases its claim and keeps bay info unbound");

            int countBeforeInvalid = data.channels.size();
            drain(embedded);
            StorageBayService.handleCreateChannel(player, packedPos, "   ");
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.NAME_INVALID
                            && data.channels.size() == countBeforeInvalid && be.boundChannel == null,
                    passed, "creating a channel with a blank name reports NAME_INVALID without creating or binding anything");

            be.broken = true;
            boolean brokenBusy = StorageBayService.createAndBind(player, be, "x") == StorageFeedback.ARRAY_BUSY
                    && StorageBayService.bind(player, be, chFree.id) == StorageFeedback.ARRAY_BUSY
                    && StorageBayService.unbind(player, be) == StorageFeedback.ARRAY_BUSY;
            boolean brokenNoModify = !StorageBayService.canModifyDrives(player, be);
            be.broken = false;
            passed = check(brokenBusy && brokenNoModify, passed,
                    "a broken array rejects create/bind/unbind with ARRAY_BUSY and disallows drive modification");

            be.boundChannel = chInUse.id;
            drain(embedded);
            StorageBayService.sendBayInfo(player, be);
            packets = drain(embedded);
            info = last(packets, BayInfoPayload.class);
            boolean staleInfoOk = info != null && !info.bound()
                    && StorageBayService.ZERO_UUID.equals(info.channelId())
                    && "".equals(info.channelName()) && info.bindable().size() == 2;
            be.boundChannel = chOtherBound.id;
            boolean nonOwnerNoModify = !StorageBayService.canModifyDrives(player, be);
            drain(embedded);
            StorageBayService.handleUnbindChannel(player, packedPos);
            packets = drain(embedded);
            boolean nonOwnerUnbindRejected = feedback(packets) == StorageFeedback.NOT_OWNER
                    && chOtherBound.id.equals(be.boundChannel)
                    && arrayId.equals(chOtherBound.boundArray)
                    && last(packets, BayInfoPayload.class) == null;
            be.boundChannel = null;
            chOtherBound.boundArray = null;
            passed = check(staleInfoOk && nonOwnerNoModify && nonOwnerUnbindRejected, passed,
                    "a stale local binding presents as unbound and a non-owner bound channel blocks drive changes and unbind");

            int countBeforeClosed = data.channels.size();
            player.doCloseContainer();
            drain(embedded);
            StorageBayService.handleCreateChannel(player, packedPos, "closed-created");
            packets = drain(embedded);
            passed = check(packets.isEmpty() && data.channels.size() == countBeforeClosed
                            && be.boundChannel == null,
                    passed, "after the bay menu is closed the handlers are ignored without packets or state changes");

            LOG.info("[bay-service-probe] bay service smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-service-probe] bay service smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be != null) {
                    if (!be.broken) {
                        for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
                            if (!be.drives.get(slot).isEmpty()) {
                                StorageBayService.trySetBaySlot(be, slot, ItemStack.EMPTY);
                            }
                        }
                        manager.onArrayBroken(be);
                    }
                    UUID cleanupArrayId = be.arrayId;
                    manager.data().driveMounts.values().removeIf(v -> cleanupArrayId.equals(v));
                    manager.loadedArrays().remove(cleanupArrayId, be);
                }
                if (driveId != null) {
                    data.drives.remove(driveId);
                }
                for (UUID id : testChannels) {
                    data.channels.remove(id);
                }
                if (player != null) {
                    if (player.containerMenu instanceof DriveArrayMenu) {
                        player.doCloseContainer();
                    }
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                level.setBlock(pos, originalState, 3);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-service-probe] bay service smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-service-probe] bay service smoke cleanup FAILED", cleanupFailure);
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
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                found = type.cast(custom.payload());
            }
        }
        return found;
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
        LOG.info("[bay-service-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
