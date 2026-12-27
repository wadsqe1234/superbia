package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.client.storage.StorageClientState;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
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
 * Development-only integration-server smoke probe for deleting a storage channel that is currently
 * mounted into a live two-drive array while its owner is subscribed and has the terminal menu open:
 * <ul>
 *   <li>{@code StorageTerminalService.handleDeleteChannel} removes the channel, sends the subscriber
 *       one {@code StorageClosedPayload(DELETED)} and the owner one OK feedback;</li>
 *   <li>the client state model resets to IDLE with rows/header/whitelist cleared and the server
 *       subscription is dropped;</li>
 *   <li>the live array keeps its physical drives and their claims, its local {@code boundChannel}
 *       is cleared and its info version bumps, while the detached channel record still holds its
 *       mounted ledger (2 drives, 15 items, revision 1) but is no longer in the channel table;</li>
 *   <li>the unbound BayInfo now reports the zero shape and lists a fresh owned free channel as
 *       bindable instead of the deleted id;</li>
 *   <li>binding the array to that fresh channel remounts both surviving drive ledgers at slots 0 and
 *       5 (15 items, revision 1, metaRevision 1) and sends a bound BayInfo.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayChannelDeleteRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-channel-delete-probe");
    private BayChannelDeleteRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        StorageSyncService sync = manager.sync();
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bay-channel-delete-player".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        UUID freshChannelId = UUID.randomUUID();
        BlockPos pos = new BlockPos(570, 140, 570);
        BlockState original = level.getBlockState(pos);
        UUID drive1Id = null;
        UUID drive2Id = null;
        DriveArrayBlockEntity be = null;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        StorageClientState client = new StorageClientState();
        Map<UUID, ServerPlayer> registeredByUuid = null;
        int passed = 0;
        try {
            LOG.info("[bay-channel-delete-probe] bay channel delete smoke begin at {}", pos);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            data.knownNames.put(playerId, "ProbeBayDelete");

            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("drive array block entity not created");
            }
            be = blockEntity;
            manager.onArrayLoaded(be);
            StorageFeedback put0 = StorageBayService.trySetBaySlot(be, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            drive1Id = driveIdOf(be.drives.get(0));
            if (put0 != StorageFeedback.OK || drive1Id == null) {
                throw new AssertionError("drive 1 setup failed: " + put0);
            }
            DriveLedger ledger1 = data.findDrive(drive1Id);
            ledger1.add(diamondId, 9L);
            ledger1.add(emeraldId, 2L);
            drive2Id = UUID.randomUUID();
            DriveLedger ledger2 = data.getOrCreateDrive(drive2Id, null);
            ledger2.add(goldId, 4L);
            StorageFeedback put5 = StorageBayService.trySetBaySlot(be, 5, driveWithId(drive2Id));
            if (put5 != StorageFeedback.OK || !drive2Id.equals(driveIdOf(be.drives.get(5)))) {
                throw new AssertionError("drive 2 setup failed: " + put5);
            }
            ChannelRecord channel = data.createChannel(channelId, "delete-chan", playerId);
            channel.mode = AccessMode.PRIVATE;
            StorageFeedback mount = manager.mountChannel(be, channel);
            ChannelRecord freshChannel = data.createChannel(freshChannelId, "fresh-chan", playerId);
            freshChannel.mode = AccessMode.PRIVATE;
            if (mount != StorageFeedback.OK) {
                throw new AssertionError("channel mount failed: " + mount);
            }

            GameProfile profile = new GameProfile(playerId, "ProbeBayDelete");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(pos.getX() + 1.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            Field byUuidField = PlayerList.class.getDeclaredField("playersByUUID");
            byUuidField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, ServerPlayer> byUuid = (Map<UUID, ServerPlayer>) byUuidField.get(server.getPlayerList());
            registeredByUuid = byUuid;
            byUuid.put(playerId, player);
            player.getInventory().setItem(0, new ItemStack(ModItems.PRIDE_TERMINAL.get()));
            drain(embedded);
            StorageTerminalService.openTerminal(player);
            drain(embedded);
            sync.subscribe(player, channelId);
            List<Object> initialPackets = drain(embedded);
            client.setSortMode(StorageClientState.SortMode.COUNT_DESC);
            boolean initialResync = feed(client, initialPackets);
            int subId = sync.subscriptionIdOf(playerId);
            passed = check(player.containerMenu instanceof StorageTerminalMenu
                            && !initialResync && subId != 0 && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.rows.size() == 3 && client.rows.get(diamondId).count == 9L
                            && client.rows.get(emeraldId).count == 2L && client.rows.get(goldId).count == 4L
                            && client.derivedTotalCount() == 15L && client.localRevision == 1L
                            && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                            && channelId.equals(channel.boundArray == null ? null : channelId)
                            && be.arrayId.equals(channel.boundArray) && channelId.equals(be.boundChannel)
                            && channel.ledger.driveCount() == 2 && channel.ledger.totalCount() == 15L
                            && channel.ledger.revision() == 1L && channel.metaRevision == 1L
                            && freshChannel.boundArray == null && freshChannel.ledger.driveCount() == 0
                            && data.findChannel(freshChannelId) == freshChannel,
                    passed, "owner has a real terminal menu open, is subscribed and SYNCED at revision 1 with 3 rows / 15 items, the two-drive channel is mounted (capacity 4096, ledger revision 1, metaRevision 1) and a fresh private channel is free");

            // ---------- delete the bound channel through the real service handler ----------
            long infoVersionBefore = be.infoVersion();
            StorageTerminalService.handleDeleteChannel(player, channelId);
            List<Object> deletePackets = drain(embedded);
            StorageClosedPayload closed = last(deletePackets, StorageClosedPayload.class);
            StorageFeedbackPayload feedback = last(deletePackets, StorageFeedbackPayload.class);
            boolean closedResult = client.onClosed(closed == null
                    ? new StorageClosedPayload(new UUID(0L, 0L), ClosedReason.DELETED.ordinal()) : closed);
            passed = check(deletePackets.size() == 2 && closed != null && feedback != null
                            && channelId.equals(closed.channelId())
                            && closed.reason() == ClosedReason.DELETED.ordinal()
                            && StorageFeedback.fromOrdinal(feedback.code()) == StorageFeedback.OK
                            && closedResult && client.phase == StorageClientState.SyncPhase.IDLE
                            && client.currentChannelId == null && client.header == null
                            && client.rows.isEmpty() && client.view().isEmpty() && client.whitelist.isEmpty()
                            && client.subscriptionId == -1 && client.localRevision == 0L
                            && client.expectedChunkSeq == 0 && client.totalEntries == 0
                            && client.receivedEntries == 0
                            && data.findChannel(channelId) == null && !sync.isSubscribed(playerId, channelId)
                            && sync.activeSubscriptionCount() == 0
                            && be.boundChannel == null && be.infoVersion() > infoVersionBefore
                            && manager.loadedArrays().get(be.arrayId) == be && !be.broken
                            && channel.boundArray == null
                            && channel.ledger.driveCount() == 2 && channel.ledger.driveAt(0) == ledger1
                            && channel.ledger.driveAt(5) == ledger2 && channel.ledger.totalCount() == 15L
                            && channel.ledger.revision() == 1L,
                    passed, "handleDeleteChannel sends exactly the DELETED closed payload and an OK feedback: the client state resets to IDLE (rows, header, whitelist, counters cleared), the server subscription is gone, the channel is removed from the table, the live array loses its local boundChannel and bumps infoVersion, while its detached record still holds both mounted drive ledgers at 15 items / revision 1");

            passed = check(drive1Id.equals(driveIdOf(be.drives.get(0))) && be.drives.get(0).getCount() == 1
                            && statsAre(be.drives.get(0), 2, 11L)
                            && drive2Id.equals(driveIdOf(be.drives.get(5))) && be.drives.get(5).getCount() == 1
                            && statsAre(be.drives.get(5), 1, 4L)
                            && be.arrayId.equals(data.driveMounts.get(drive1Id))
                            && be.arrayId.equals(data.driveMounts.get(drive2Id))
                            && data.findDrive(drive1Id) == ledger1 && ledger1.totalCount() == 11L
                            && data.findDrive(drive2Id) == ledger2 && ledger2.totalCount() == 4L,
                    passed, "after the channel deletion the live array still physically holds both drives with their ids and DRIVE_STATS, both ids remain claimed by the array, and both drive ledgers keep their own 11 and 4 items");

            BayInfoPayload unboundInfo = StorageBayService.buildBayInfo(player, be);
            passed = check(unboundInfo.pos() == pos.asLong() && !unboundInfo.bound()
                            && unboundInfo.channelId().equals(new UUID(0L, 0L))
                            && unboundInfo.channelName().isEmpty() && unboundInfo.ownerName().isEmpty()
                            && !unboundInfo.owner() && !unboundInfo.publicAccess()
                            && unboundInfo.installedDrives() == 0 && unboundInfo.typeCapacity() == 0
                            && unboundInfo.typeCount() == 0 && unboundInfo.totalCount() == 0L
                            && unboundInfo.bindable().size() == 1
                            && freshChannelId.equals(unboundInfo.bindable().get(0).id())
                            && "fresh-chan".equals(unboundInfo.bindable().get(0).name())
                            && unboundInfo.bindable().get(0).canManage(),
                    passed, "after the deletion the array's BayInfo is the unbound zero shape and its bindable list contains exactly the fresh owned free channel (not the deleted id)");

            // ---------- rebind the same array to the fresh channel ----------
            StorageFeedback rebind = StorageBayService.bind(player, be, freshChannelId);
            List<Object> rebindPackets = drain(embedded);
            BayInfoPayload boundInfo = last(rebindPackets, BayInfoPayload.class);
            StorageChannelMetaPayload rebindMeta = last(rebindPackets, StorageChannelMetaPayload.class);
            // The only subscription was closed by the deletion, so the rebind's meta broadcast reaches nobody:
            // only the direct BayInfo response to the placing/using player is written.
            passed = check(rebind == StorageFeedback.OK && rebindPackets.size() == 1
                            && rebindMeta == null
                            && boundInfo != null && boundInfo.pos() == pos.asLong() && boundInfo.bound()
                            && freshChannelId.equals(boundInfo.channelId())
                            && "fresh-chan".equals(boundInfo.channelName())
                            && "ProbeBayDelete".equals(boundInfo.ownerName()) && boundInfo.owner()
                            && !boundInfo.publicAccess() && boundInfo.installedDrives() == 2
                            && boundInfo.typeCapacity() == 4096 && boundInfo.typeCount() == 3
                            && boundInfo.totalCount() == 15L && boundInfo.bindable().isEmpty()
                            && be.arrayId.equals(freshChannel.boundArray)
                            && freshChannelId.equals(be.boundChannel)
                            && freshChannel.ledger.driveCount() == 2
                            && freshChannel.ledger.driveAt(0) == ledger1
                            && freshChannel.ledger.driveAt(5) == ledger2
                            && freshChannel.ledger.typeCount() == 3
                            && freshChannel.ledger.getCount(diamondId) == 9L
                            && freshChannel.ledger.getCount(emeraldId) == 2L
                            && freshChannel.ledger.getCount(goldId) == 4L
                            && freshChannel.ledger.totalCount() == 15L && freshChannel.ledger.revision() == 1L
                            && freshChannel.metaRevision == 1L
                            && data.findChannel(channelId) == null && data.findChannel(freshChannelId) == freshChannel
                            && channel.ledger.driveCount() == 2 && channel.ledger.totalCount() == 15L,
                    passed, "binding the array to the fresh channel emits only the direct bound BayInfo (3 types, 15 items) because the deletion closed the sole subscription, and remounts both surviving drive ledgers at slots 0 and 5 into the new channel at revision 1 with metaRevision 1");

            LOG.info("[bay-channel-delete-probe] bay channel delete smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-channel-delete-probe] bay channel delete smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    sync.unsubscribe(player);
                    if (player.containerMenu instanceof StorageTerminalMenu) {
                        player.doCloseContainer();
                    }
                }
                if (be != null) {
                    manager.onArrayBroken(be);
                }
                level.setBlock(pos, original, 3);
                data.channels.remove(channelId);
                data.channels.remove(freshChannelId);
                if (drive1Id != null) {
                    data.drives.remove(drive1Id);
                    data.driveMounts.remove(drive1Id);
                }
                if (drive2Id != null) {
                    data.drives.remove(drive2Id);
                    data.driveMounts.remove(drive2Id);
                }
                if (be != null && be.arrayId != null) {
                    UUID cleanupArrayId = be.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, be);
                }
                if (registeredByUuid != null) {
                    registeredByUuid.remove(playerId);
                }
                removePlayerListCache(server, playerId);
                if (embedded != null) {
                    embedded.close();
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-channel-delete-probe] bay channel delete smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(original));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-channel-delete-probe] bay channel delete smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static boolean feed(StorageClientState client, List<Object> packets) {
        boolean resync = false;
        for (Object packet : packets) {
            if (!(packet instanceof ClientboundCustomPayloadPacket custom)) {
                continue;
            }
            Object payload = custom.payload();
            if (payload instanceof StorageHeaderPayload header) {
                client.resetForHeader(header);
            } else if (payload instanceof StorageWhitelistPayload whitelist) {
                client.onWhitelist(whitelist);
            } else if (payload instanceof StorageSnapshotChunkPayload chunk) {
                resync |= client.onChunk(chunk);
            } else if (payload instanceof StorageSnapshotCompletePayload complete) {
                resync |= client.onComplete(complete);
            } else if (payload instanceof StorageDeltaPayload delta) {
                resync |= client.onDelta(delta);
            } else if (payload instanceof StorageChannelMetaPayload meta) {
                client.onMeta(meta);
            } else if (payload instanceof StorageClosedPayload closed) {
                client.onClosed(closed);
            }
        }
        return resync;
    }

    private static ItemStack driveWithId(UUID id) {
        ItemStack stack = new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
        stack.set(ModDataComponents.DRIVE_ID.get(), id);
        return stack;
    }

    private static UUID driveIdOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.get(ModDataComponents.DRIVE_ID.get());
    }

    private static boolean statsAre(ItemStack stack, int types, long total) {
        DriveStats stats = stack.get(ModDataComponents.DRIVE_STATS.get());
        return stats != null && stats.usedTypes() == types && stats.totalCount() == total;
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bay-channel-delete-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
