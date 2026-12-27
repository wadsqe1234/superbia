package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.client.storage.StorageClientState;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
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
import net.minecraft.world.item.Item;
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
 * Development-only integration-server smoke probe for the sync notifications a live subscriber
 * receives across the full lifecycle of a bound two-drive array:
 * <ul>
 *   <li>subscribed at revision 1 with diamond 9, emerald 2, gold 4 (two drives, capacity 4096);</li>
 *   <li>{@code StorageBayService.unbind} immediately sends one meta payload with 0 drives / capacity
 *       0 plus an unbound zero BayInfo whose bindable list contains the just-freed channel; the
 *       next tick sends tombstones for all three types; physical drives, claims, DRIVE_STATS and the
 *       drive ledgers stay, and the channel ledger is emptied;</li>
 *   <li>{@code StorageBayService.bind} back to the same channel immediately sends meta with 2 drives
 *       / capacity 4096 plus a bound BayInfo (3 types, 15 items); the next tick sends positive deltas
 *       for all three types and the client rows repopulate;</li>
 *   <li>{@code StorageManager.onArrayBroken} immediately sends meta with 0 drives / capacity 0 and
 *       the next tick sends tombstones for all three types; the subscription survives (the channel
 *       still exists and stays unbound), the array item carries both drives, and the array, claims
 *       and ledger are released;</li>
 *   <li>the pure {@link StorageClientState} mirrors all eight deltas/meta updates as SYNCED
 *       transitions (3 rows -&gt; empty -&gt; 3 rows -&gt; empty) at revisions 1 -&gt; 2 -&gt; 3 -&gt; 4.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayUnbindDestroySyncNotifyRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-lifecycle-sync-probe");
    private BayUnbindDestroySyncNotifyRuntimeProbe() {}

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
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bay-lifecycle-player".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        BlockPos pos = new BlockPos(564, 140, 564);
        BlockState original = level.getBlockState(pos);
        UUID drive1Id = null;
        UUID drive2Id = null;
        DriveArrayBlockEntity be = null;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        Map<UUID, ServerPlayer> registeredByUuid = null;
        int passed = 0;
        try {
            LOG.info("[bay-lifecycle-sync-probe] bay unbind/rebind/destroy sync notify smoke begin at {}", pos);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            data.knownNames.put(playerId, "ProbeBayUnbind");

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
            ChannelRecord channel = data.createChannel(channelId, "bay-lifecycle-chan", playerId);
            channel.mode = AccessMode.PRIVATE;
            StorageFeedback mount = manager.mountChannel(be, channel);
            if (mount != StorageFeedback.OK) {
                throw new AssertionError("channel mount failed: " + mount);
            }

            GameProfile profile = new GameProfile(playerId, "ProbeBayUnbind");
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
            drain(embedded);
            sync.subscribe(player, channelId);
            List<Object> initialPackets = drain(embedded);
            StorageClientState client = new StorageClientState();
            client.setSortMode(StorageClientState.SortMode.COUNT_DESC);
            boolean initialResync = feed(client, initialPackets);
            int subId = sync.subscriptionIdOf(playerId);
            passed = check(!initialResync && subId != 0 && client.phase == StorageClientState.SyncPhase.SYNCED
                            && channelId.equals(client.currentChannelId) && client.subscriptionId == subId
                            && client.localRevision == 1L && client.rows.size() == 3
                            && client.rows.get(diamondId).count == 9L && client.rows.get(emeraldId).count == 2L
                            && client.rows.get(goldId).count == 4L
                            && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 15L
                            && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                            && client.header.typeCount() == 3 && client.header.totalCount() == 15L
                            && client.header.revision() == 1L
                            && channel.boundArray.equals(be.arrayId) && channelId.equals(be.boundChannel)
                            && channel.ledger.driveCount() == 2 && channel.ledger.totalCount() == 15L
                            && channel.ledger.revision() == 1L && channel.metaRevision == 1L
                            && statsAre(be.drives.get(0), 2, 11L) && statsAre(be.drives.get(5), 1, 4L),
                    passed, "subscribed owner is SYNCED at revision 1 with diamond 9, emerald 2 and gold 4 across two drives (capacity 4096), ledger revision 1 and metaRevision 1");

            // ---------- unbind ----------
            StorageFeedback unbind = StorageBayService.unbind(player, be);
            List<Object> unbindPackets = drain(embedded);
            StorageChannelMetaPayload unbindMeta = last(unbindPackets, StorageChannelMetaPayload.class);
            BayInfoPayload unbindInfo = last(unbindPackets, BayInfoPayload.class);
            boolean unbindNoDelta = last(unbindPackets, StorageDeltaPayload.class) == null;
            boolean unbindFeedResync = feed(client, unbindPackets);
            passed = check(unbind == StorageFeedback.OK && unbindPackets.size() == 2
                            && unbindMeta != null && unbindNoDelta && unbindInfo != null
                            && channelId.equals(unbindMeta.channelId()) && "bay-lifecycle-chan".equals(unbindMeta.name())
                            && "ProbeBayUnbind".equals(unbindMeta.ownerName()) && !unbindMeta.publicAccess()
                            && unbindMeta.installedDrives() == 0 && unbindMeta.typeCapacity() == 0
                            && !unbindInfo.bound() && unbindInfo.channelId().equals(new UUID(0L, 0L))
                            && unbindInfo.channelName().isEmpty() && unbindInfo.ownerName().isEmpty()
                            && !unbindInfo.owner() && !unbindInfo.publicAccess()
                            && unbindInfo.installedDrives() == 0 && unbindInfo.typeCapacity() == 0
                            && unbindInfo.typeCount() == 0 && unbindInfo.totalCount() == 0L
                            && unbindInfo.bindable().size() == 1
                            && channelId.equals(unbindInfo.bindable().get(0).id())
                            && unbindInfo.bindable().get(0).canManage()
                            && !unbindFeedResync && client.localRevision == 1L && client.rows.size() == 3
                            && client.header.installedDrives() == 0 && client.header.typeCapacity() == 0
                            && channel.boundArray == null && be.boundChannel == null
                            && channel.ledger.driveCount() == 0 && channel.ledger.typeCount() == 0
                            && channel.ledger.totalCount() == 0L && channel.ledger.revision() == 3L
                            && channel.metaRevision == 2L
                            && drive1Id.equals(driveIdOf(be.drives.get(0))) && statsAre(be.drives.get(0), 2, 11L)
                            && drive2Id.equals(driveIdOf(be.drives.get(5))) && statsAre(be.drives.get(5), 1, 4L)
                            && be.arrayId.equals(data.driveMounts.get(drive1Id))
                            && be.arrayId.equals(data.driveMounts.get(drive2Id))
                            && ledger1.totalCount() == 11L && ledger2.totalCount() == 4L,
                    passed, "unbind immediately emits exactly a meta payload (0 drives / capacity 0) and an unbound zero BayInfo that lists the freed channel as bindable; the client header drops to 0/0 while rows stay at revision 1, and server-side the ledger empties at revision 3 with metaRevision 2 while physical drives, DRIVE_STATS, claims and drive ledgers stay");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> unbindTickPackets = drain(embedded);
            StorageDeltaPayload unbindDelta = last(unbindTickPackets, StorageDeltaPayload.class);
            boolean unbindDeltaOk = deltaMatches(unbindDelta, subId, 1L, 2L,
                    Map.of(diamondId, 0L, emeraldId, 0L, goldId, 0L), Map.of());
            boolean unbindTickResync = feed(client, unbindTickPackets);
            passed = check(unbindDeltaOk && unbindTickPackets.size() == 1 && !unbindTickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 2L && client.rows.isEmpty() && client.view().isEmpty()
                            && client.derivedTypeCount() == 0 && client.derivedTotalCount() == 0L
                            && client.subscriptionId == subId && sync.isSubscribed(playerId, channelId),
                    passed, "the tick after unbind emits one delta base 1 -> 2 with count-0 tombstones for diamond, emerald and gold; the client clears all rows at revision 2 and stays subscribed");

            // ---------- rebind to the same channel ----------
            StorageFeedback rebind = StorageBayService.bind(player, be, channelId);
            List<Object> rebindPackets = drain(embedded);
            StorageChannelMetaPayload rebindMeta = last(rebindPackets, StorageChannelMetaPayload.class);
            BayInfoPayload rebindInfo = last(rebindPackets, BayInfoPayload.class);
            boolean rebindNoDelta = last(rebindPackets, StorageDeltaPayload.class) == null;
            boolean rebindFeedResync = feed(client, rebindPackets);
            passed = check(rebind == StorageFeedback.OK && rebindPackets.size() == 2
                            && rebindMeta != null && rebindNoDelta && rebindInfo != null
                            && rebindMeta.installedDrives() == 2 && rebindMeta.typeCapacity() == 4096
                            && rebindInfo.pos() == pos.asLong() && rebindInfo.bound()
                            && channelId.equals(rebindInfo.channelId())
                            && "bay-lifecycle-chan".equals(rebindInfo.channelName())
                            && "ProbeBayUnbind".equals(rebindInfo.ownerName()) && rebindInfo.owner()
                            && !rebindInfo.publicAccess() && rebindInfo.installedDrives() == 2
                            && rebindInfo.typeCapacity() == 4096 && rebindInfo.typeCount() == 3
                            && rebindInfo.totalCount() == 15L && rebindInfo.bindable().isEmpty()
                            && !rebindFeedResync && client.rows.isEmpty() && client.localRevision == 2L
                            && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                            && be.arrayId.equals(channel.boundArray) && channelId.equals(be.boundChannel)
                            && channel.ledger.driveCount() == 2 && channel.ledger.typeCount() == 3
                            && channel.ledger.totalCount() == 15L && channel.ledger.revision() == 4L
                            && channel.metaRevision == 3L
                            && be.arrayId.equals(data.driveMounts.get(drive1Id))
                            && be.arrayId.equals(data.driveMounts.get(drive2Id)),
                    passed, "binding the array back to the same channel immediately emits meta (2 drives / capacity 4096) and a bound BayInfo (3 types, 15 items, owner true, no bindable rows) with no delta yet; the client header is 4096 again while rows stay empty at revision 2, and the channel ledger is back to 15 items at revision 4 with metaRevision 3");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> rebindTickPackets = drain(embedded);
            StorageDeltaPayload rebindDelta = last(rebindTickPackets, StorageDeltaPayload.class);
            boolean rebindDeltaOk = deltaMatches(rebindDelta, subId, 2L, 3L,
                    Map.of(diamondId, 9L, emeraldId, 2L, goldId, 4L),
                    Map.of(diamondId, Items.DIAMOND, emeraldId, Items.EMERALD, goldId, Items.GOLD_INGOT));
            boolean rebindTickResync = feed(client, rebindTickPackets);
            passed = check(rebindDeltaOk && rebindTickPackets.size() == 1 && !rebindTickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 3L && client.rows.size() == 3
                            && client.rows.get(diamondId).count == 9L && client.rows.get(emeraldId).count == 2L
                            && client.rows.get(goldId).count == 4L
                            && client.rows.get(diamondId).descriptor.is(Items.DIAMOND)
                            && client.rows.get(emeraldId).descriptor.is(Items.EMERALD)
                            && client.rows.get(goldId).descriptor.is(Items.GOLD_INGOT)
                            && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 15L
                            && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                            && viewOrder(client, diamondId, goldId, emeraldId),
                    passed, "the tick after rebinding emits one delta base 2 -> 3 with positive diamond 9, emerald 2 and gold 4; the client repopulates all three rows at revision 3 with 15 items in COUNT_DESC order diamond 9 / gold 4 / emerald 2");

            // ---------- destroy the bound array while the subscriber is live ----------
            ItemStack drop = manager.onArrayBroken(be);
            ArrayDriveContents carried = drop.get(ModDataComponents.ARRAY_DRIVES.get());
            List<Object> destroyPackets = drain(embedded);
            StorageChannelMetaPayload destroyMeta = last(destroyPackets, StorageChannelMetaPayload.class);
            boolean destroyNoDelta = last(destroyPackets, StorageDeltaPayload.class) == null;
            boolean destroyFeedResync = feed(client, destroyPackets);
            boolean dropCarriesBoth = carried != null && carried.entries().size() == 2;
            if (dropCarriesBoth) {
                for (var entry : carried.entries()) {
                    UUID id = driveIdOf(entry.stack());
                    dropCarriesBoth &= (entry.slot() == 0 && drive1Id.equals(id))
                            || (entry.slot() == 5 && drive2Id.equals(id));
                }
            }
            passed = check(be.broken && drop.is(DriveArrayRegistrations.ITEM.get()) && dropCarriesBoth
                            && destroyPackets.size() == 1 && destroyMeta != null && destroyNoDelta
                            && destroyMeta.installedDrives() == 0 && destroyMeta.typeCapacity() == 0
                            && channelId.equals(destroyMeta.channelId())
                            && !destroyFeedResync && client.rows.size() == 3 && client.localRevision == 3L
                            && client.header.installedDrives() == 0 && client.header.typeCapacity() == 0
                            && channel.boundArray == null && be.boundChannel == null && be.drives.get(0).isEmpty()
                            && be.drives.get(5).isEmpty() && channel.ledger.driveCount() == 0
                            && channel.ledger.typeCount() == 0 && channel.ledger.totalCount() == 0L
                            && channel.ledger.revision() == 6L && channel.metaRevision == 4L
                            && data.driveMounts.get(drive1Id) == null && data.driveMounts.get(drive2Id) == null
                            && data.findDrive(drive1Id) == ledger1 && ledger1.totalCount() == 11L
                            && data.findDrive(drive2Id) == ledger2 && ledger2.totalCount() == 4L,
                    passed, "destroying the bound array drops one array item carrying both drives and immediately emits only a meta payload (0 drives / capacity 0); the client header drops to 0/0 while rows stay at revision 3, the ledger empties at revision 6 with metaRevision 4, and the array slots and claims are released while the drive ledgers keep their counts");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> destroyTickPackets = drain(embedded);
            StorageDeltaPayload destroyDelta = last(destroyTickPackets, StorageDeltaPayload.class);
            boolean destroyDeltaOk = deltaMatches(destroyDelta, subId, 3L, 4L,
                    Map.of(diamondId, 0L, emeraldId, 0L, goldId, 0L), Map.of());
            boolean destroyTickResync = feed(client, destroyTickPackets);
            passed = check(destroyDeltaOk && destroyTickPackets.size() == 1 && !destroyTickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 4L && client.rows.isEmpty() && client.view().isEmpty()
                            && client.derivedTypeCount() == 0 && client.derivedTotalCount() == 0L
                            && client.header.installedDrives() == 0 && client.header.typeCapacity() == 0
                            && client.subscriptionId == subId && sync.isSubscribed(playerId, channelId)
                            && data.findChannel(channelId) != null,
                    passed, "the tick after destruction emits one delta base 3 -> 4 with count-0 tombstones for all three types; the client ends SYNCED at revision 4 with no rows, zero derived totals and the same subscription id, because the surviving unbound channel keeps the subscription alive");

            LOG.info("[bay-lifecycle-sync-probe] bay unbind/rebind/destroy sync notify smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-lifecycle-sync-probe] bay unbind/rebind/destroy sync notify smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    sync.unsubscribe(player);
                }
                if (be != null) {
                    manager.onArrayBroken(be);
                }
                level.setBlock(pos, original, 3);
                data.channels.remove(channelId);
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
                LOG.info("[bay-lifecycle-sync-probe] bay unbind/rebind/destroy sync notify smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(original));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-lifecycle-sync-probe] bay unbind/rebind/destroy sync notify smoke cleanup FAILED", cleanupFailure);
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

    private static boolean deltaMatches(StorageDeltaPayload delta, int subscriptionId, long base, long revision,
                                        Map<Integer, Long> expectedCounts, Map<Integer, Item> items) {
        if (delta == null || delta.subscriptionId() != subscriptionId
                || delta.baseRevision() != base || delta.revision() != revision
                || delta.deltas().size() != expectedCounts.size()) {
            return false;
        }
        Map<Integer, Long> seen = new LinkedHashMap<>();
        for (DeltaEntry entry : delta.deltas()) {
            int typeId = entry.typeId();
            if (seen.containsKey(typeId) || !expectedCounts.containsKey(typeId)) {
                return false;
            }
            long expected = expectedCounts.get(typeId);
            if (entry.newCount() != expected) {
                return false;
            }
            if (expected == 0L) {
                if (entry.descriptor() != null) {
                    return false;
                }
            } else {
                Item expectedItem = items.get(typeId);
                if (expectedItem == null || entry.descriptor() == null || !entry.descriptor().is(expectedItem)
                        || entry.descriptor().getCount() != 1) {
                    return false;
                }
            }
            seen.put(typeId, expected);
        }
        return seen.equals(expectedCounts);
    }

    private static boolean viewOrder(StorageClientState client, int... expectedTypeIds) {
        List<StorageClientState.Row> view = client.view();
        if (view.size() != expectedTypeIds.length) {
            return false;
        }
        for (int i = 0; i < expectedTypeIds.length; i++) {
            if (view.get(i).typeId != expectedTypeIds[i]) {
                return false;
            }
        }
        return true;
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
        LOG.info("[bay-lifecycle-sync-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
