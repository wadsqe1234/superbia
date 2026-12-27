package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.TypeEntry;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Development-only dedicated-server smoke probe for storage sync boundary branches, driven through
 * real StorageSyncService subscriptions and StorageEvents.onServerTick with fake players registered
 * temporarily in PlayerList.playersByUUID:
 * <ul>
 *   <li>a syncing subscription whose pending queue reaches exactly MAX_PENDING_SYNCING stays on its
 *       stream, and one more pending type restarts the snapshot under a new subscription id with a
 *       fresh header, whitelist, zeroed sequence and discarded pending entries;</li>
 *   <li>a single row larger than a packet travels alone in both snapshot and delta streams;</li>
 *   <li>onContentCleared ignores null, empty and foreign-channel requests and turns matching types
 *       into tombstone deltas;</li>
 *   <li>subscription id allocation wraps from 0 and from Integer.MAX_VALUE, silently dropping the
 *       other live subscriptions before ids are reused;</li>
 *   <li>the 128 KiB global soft cap rotates between five subscribers whose oversized rows are charged
 *       in full and may overdraw the tick budget.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SyncBoundaryRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/sync-boundary-probe");
    private static final int HEAVY_COUNT = 160;
    private static final int HEAVY_NAME_PADDING = 400;
    private static final int GIANT_NAME_PADDING = 40000;
    private static final Field NEXT_ID = field(StorageSyncService.class, "nextSubscriptionId");
    private static final Field ROUND_ROBIN = field(StorageSyncService.class, "roundRobinCursor");
    private static final Field SUBSCRIPTIONS = field(StorageSyncService.class, "subscriptions");
    private SyncBoundaryRuntimeProbe() {}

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
        UUID channelHId = UUID.randomUUID();
        UUID channelOId = UUID.randomUUID();
        UUID channelAId = UUID.randomUUID();
        UUID driveHId = UUID.randomUUID();
        UUID driveOId = UUID.randomUUID();
        UUID driveWId = UUID.randomUUID();
        UUID[] playerIds = new UUID[5];
        for (int i = 0; i < playerIds.length; i++) {
            playerIds[i] = UUID.nameUUIDFromBytes(("superbia-sync-boundary-" + i).getBytes(StandardCharsets.UTF_8));
        }
        FakeClient[] clients = new FakeClient[5];
        Map<UUID, ServerPlayer> registeredByUuid = null;
        Integer savedCursor = null;
        Integer savedNextId = null;
        int passed = 0;
        try {
            LOG.info("[sync-boundary-probe] sync boundary smoke begin");
            savedCursor = intField(ROUND_ROBIN, sync);
            savedNextId = intField(NEXT_ID, sync);

            // ---------- fixture: heavy channel with many medium custom-name rows ----------
            ChannelRecord channelH = data.createChannel(channelHId, "boundary-heavy", playerIds[0]);
            channelH.mode = AccessMode.PRIVATE;
            for (int i = 1; i < 5; i++) {
                channelH.whitelist.add(playerIds[i]);
            }
            DriveLedger driveH = data.getOrCreateDrive(driveHId, null);
            int[] heavyTypeIds = new int[HEAVY_COUNT];
            long[] heavyCounts = new long[HEAVY_COUNT];
            String[] heavyNames = new String[HEAVY_COUNT];
            for (int i = 0; i < HEAVY_COUNT; i++) {
                String name = "sb-" + i + "-" + "y".repeat(HEAVY_NAME_PADDING);
                ItemStack stack = new ItemStack(Items.DIAMOND);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
                int typeId = data.types.intern(stack);
                heavyTypeIds[i] = typeId;
                heavyCounts[i] = i + 1L;
                heavyNames[i] = name;
                driveH.add(typeId, heavyCounts[i]);
            }
            if (!channelH.ledger.mount(0, driveH)) {
                throw new AssertionError("channelH drive mount failed");
            }

            // ---------- fixture: oversized channel (small, giant, small) ----------
            ChannelRecord channelO = data.createChannel(channelOId, "boundary-oversize", playerIds[0]);
            channelO.mode = AccessMode.PRIVATE;
            for (int i = 1; i < 5; i++) {
                channelO.whitelist.add(playerIds[i]);
            }
            DriveLedger driveO = data.getOrCreateDrive(driveOId, null);
            int stoneType = data.types.intern(new ItemStack(Items.STONE));
            String giantName = "GIANT-" + "z".repeat(GIANT_NAME_PADDING);
            ItemStack giantStack = new ItemStack(Items.DIAMOND);
            giantStack.set(DataComponents.CUSTOM_NAME, Component.literal(giantName));
            int giantType = data.types.intern(giantStack);
            int emeraldType = data.types.intern(new ItemStack(Items.EMERALD));
            driveO.add(stoneType, 3L);
            driveO.add(giantType, 5L);
            driveO.add(emeraldType, 2L);
            if (!channelO.ledger.mount(0, driveO)) {
                throw new AssertionError("channelO drive mount failed");
            }

            // ---------- fixture: public wrap channel ----------
            ChannelRecord channelA = data.createChannel(channelAId, "boundary-wrap", playerIds[0]);
            channelA.mode = AccessMode.PUBLIC;
            DriveLedger driveW = data.getOrCreateDrive(driveWId, null);
            int diamondType = data.types.intern(new ItemStack(Items.DIAMOND));
            driveW.add(diamondType, 5L);
            if (!channelA.ledger.mount(0, driveW)) {
                throw new AssertionError("channelA drive mount failed");
            }
            for (int i = 0; i < clients.length; i++) {
                data.knownNames.put(playerIds[i], "Boundary" + i);
            }
            for (int i = 0; i < clients.length; i++) {
                clients[i] = new FakeClient(server, level, playerIds[i], "Boundary" + i);
            }
            Field byUuidField = PlayerList.class.getDeclaredField("playersByUUID");
            byUuidField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, ServerPlayer> byUuid = (Map<UUID, ServerPlayer>) byUuidField.get(server.getPlayerList());
            registeredByUuid = byUuid;
            for (FakeClient client : clients) {
                byUuid.put(client.player.getUUID(), client.player);
            }
            boolean registered = true;
            for (FakeClient client : clients) {
                registered &= server.getPlayerList().getPlayer(client.player.getUUID()) == client.player;
            }
            long expectedHeavyTotal = (long) HEAVY_COUNT * (HEAVY_COUNT + 1L) / 2L;
            passed = check(registered
                            && stoneType < giantType && giantType < emeraldType
                            && channelH.ledger.typeCount() == HEAVY_COUNT
                            && channelH.ledger.totalCount() == expectedHeavyTotal
                            && channelH.ledger.revision() == 1L
                            && channelO.ledger.typeCount() == 3 && channelO.ledger.totalCount() == 10L
                            && channelO.ledger.revision() == 1L
                            && channelA.ledger.typeCount() == 1 && channelA.ledger.totalCount() == 5L
                            && channelA.ledger.revision() == 1L,
                    passed, "five fake players are registered and the heavy, oversized and wrap channels carry their drive ledgers");

            // ---------- syncing pending boundary and snapshot restart ----------
            FakeClient p0 = clients[0];
            p0.drain();
            sync.subscribe(p0.player, channelHId);
            List<Object> hInitial = p0.drain();
            StorageHeaderPayload hHeader = last(hInitial, StorageHeaderPayload.class);
            List<StorageSnapshotChunkPayload> hInitialChunks = new ArrayList<>();
            collect(hInitial, StorageSnapshotChunkPayload.class, hInitialChunks);
            int hSub = sync.subscriptionIdOf(playerIds[0]);
            int initialWireBytes = chunkWireBytes(server, hInitialChunks);
            passed = check(hSub != 0 && sync.isSubscribed(playerIds[0], channelHId)
                            && hHeader != null && hHeader.subscriptionId() == hSub
                            && channelHId.equals(hHeader.channelId())
                            && "boundary-heavy".equals(hHeader.name()) && hHeader.canManage()
                            && hHeader.typeCount() == HEAVY_COUNT && hHeader.totalCount() == expectedHeavyTotal
                            && hHeader.revision() == 1L
                            && !hInitialChunks.isEmpty() && chunksSequential(hInitialChunks, hSub, 0)
                            && initialWireBytes > 0
                            && initialWireBytes <= StorageSyncService.SNAPSHOT_BYTES_PER_TICK
                            && last(hInitial, StorageSnapshotCompletePayload.class) == null,
                    passed, "subscribing to the heavy channel streams a partial snapshot under the per-tick snapshot budget");

            IntLongMap boundary = new IntLongMap();
            for (int i = 0; i < StorageSyncService.MAX_PENDING_SYNCING; i++) {
                // IntLongMap only stores strictly positive values; the service reads the final ledger count itself.
                boundary.put(i, 1L);
            }
            sync.onContentChanged(channelH, boundary);
            StorageSyncService.Subscription subH = subscriptions(sync).get(playerIds[0]);
            List<Object> afterBoundary = p0.drain();
            passed = check(subH != null && subH.id == hSub
                            && subH.phase == StorageSyncService.Subscription.Phase.SYNCING
                            && subH.pending.size() == StorageSyncService.MAX_PENDING_SYNCING
                            && afterBoundary.isEmpty(),
                    passed, "exactly MAX_PENDING_SYNCING pending types while syncing neither restarts the snapshot nor sends packets");

            boundary.put(StorageSyncService.MAX_PENDING_SYNCING, 1L);
            sync.onContentChanged(channelH, boundary);
            List<Object> afterOverflow = p0.drain();
            StorageHeaderPayload restartHeader = last(afterOverflow, StorageHeaderPayload.class);
            StorageWhitelistPayload restartWhitelist = last(afterOverflow, StorageWhitelistPayload.class);
            List<StorageSnapshotChunkPayload> restartChunks = new ArrayList<>();
            collect(afterOverflow, StorageSnapshotChunkPayload.class, restartChunks);
            subH = subscriptions(sync).get(playerIds[0]);
            int restartedSub = sync.subscriptionIdOf(playerIds[0]);
            passed = check(sync.isSubscribed(playerIds[0], channelHId) && subH != null
                            && restartedSub != 0 && restartedSub != hSub && subH.id == restartedSub
                            && subH.phase == StorageSyncService.Subscription.Phase.SYNCING
                            && subH.pending.isEmpty() && subH.cursor > 0 && subH.cursor < HEAVY_COUNT
                            && subH.nextSeq == restartChunks.size()
                            && restartHeader != null && restartHeader.subscriptionId() == restartedSub
                            && "boundary-heavy".equals(restartHeader.name())
                            && restartHeader.typeCount() == HEAVY_COUNT
                            && restartHeader.totalCount() == expectedHeavyTotal && restartHeader.revision() == 1L
                            && restartWhitelist != null && restartWhitelist.entries().size() == 4
                            && !restartChunks.isEmpty() && chunksSequential(restartChunks, restartedSub, 0)
                            && chunkWireBytes(server, restartChunks) > 0
                            && chunkWireBytes(server, restartChunks) <= StorageSyncService.SNAPSHOT_BYTES_PER_TICK
                            && last(afterOverflow, StorageSnapshotCompletePayload.class) == null,
                    passed, "the 4097th pending type restarts the snapshot with a new id, a fresh header and whitelist, sequence 0 and a cleared pending queue");

            List<StorageSnapshotChunkPayload> restartedChunks = new ArrayList<>(restartChunks);
            List<StorageSnapshotCompletePayload> restartedCompletes = new ArrayList<>();
            int heavyTicks = 0;
            boolean perTickBudgetOk = true;
            while (restartedCompletes.isEmpty() && heavyTicks < 20) {
                StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
                heavyTicks++;
                List<Object> packets = p0.drain();
                List<StorageSnapshotChunkPayload> tickChunks = new ArrayList<>();
                collect(packets, StorageSnapshotChunkPayload.class, tickChunks);
                restartedChunks.addAll(tickChunks);
                if (chunkWireBytes(server, tickChunks) > StorageSyncService.SNAPSHOT_BYTES_PER_TICK) {
                    perTickBudgetOk = false;
                }
                collect(packets, StorageSnapshotCompletePayload.class, restartedCompletes);
            }
            StorageSnapshotCompletePayload restartedComplete = restartedCompletes.isEmpty() ? null
                    : restartedCompletes.get(0);
            Set<Integer> seenHeavy = new HashSet<>();
            boolean heavyRowsOk = chunksSequential(restartedChunks, restartedSub, 0);
            int heavyRowCount = 0;
            for (StorageSnapshotChunkPayload chunk : restartedChunks) {
                for (TypeEntry entry : chunk.entries()) {
                    heavyRowCount++;
                    int index = -1;
                    for (int i = 0; i < HEAVY_COUNT; i++) {
                        if (heavyTypeIds[i] == entry.typeId()) {
                            index = i;
                            break;
                        }
                    }
                    if (index < 0 || entry.count() != heavyCounts[index]
                            || !hasCustomName(entry.descriptor(), heavyNames[index])
                            || !seenHeavy.add(entry.typeId())) {
                        heavyRowsOk = false;
                    }
                }
            }
            boolean perSubscriberSnapshotOk = initialWireBytes <= StorageSyncService.SNAPSHOT_BYTES_PER_TICK;
            passed = check(restartedCompletes.size() == 1 && restartedComplete != null
                            && restartedComplete.subscriptionId() == restartedSub
                            && restartedComplete.totalEntries() == HEAVY_COUNT
                            && restartedComplete.revision() == 1L
                            && heavyTicks >= 1 && heavyTicks < 20
                            && heavyRowsOk && perTickBudgetOk && perSubscriberSnapshotOk
                            && heavyRowCount == HEAVY_COUNT && seenHeavy.size() == HEAVY_COUNT
                            && allHeavySeen(seenHeavy, heavyTypeIds)
                            && last(p0.drain(), StorageDeltaPayload.class) == null,
                    passed, "the restarted snapshot completes one row per heavy type under a new id while each tick stays within the per-subscriber snapshot budget");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> afterRestartComplete = p0.drain();
            StorageSyncService.Subscription settledSub = subscriptions(sync).get(playerIds[0]);
            passed = check(last(afterRestartComplete, StorageDeltaPayload.class) == null
                            && settledSub != null && settledSub.phase == StorageSyncService.Subscription.Phase.SYNCED
                            && settledSub.pending.isEmpty()
                            && sync.isSubscribed(playerIds[0], channelHId),
                    passed, "no stale delta from the discarded 4097 pending types is flushed after the restarted snapshot completes");
            sync.unsubscribe(p0.player);
            p0.drain();

            // ---------- oversized snapshot rows ----------
            p0.drain();
            sync.subscribe(p0.player, channelOId);
            List<Object> oInitial = p0.drain();
            StorageHeaderPayload oHeader = last(oInitial, StorageHeaderPayload.class);
            List<StorageSnapshotChunkPayload> oInitialChunks = new ArrayList<>();
            collect(oInitial, StorageSnapshotChunkPayload.class, oInitialChunks);
            int oSub = sync.subscriptionIdOf(playerIds[0]);
            passed = check(oSub != 0 && oSub != restartedSub && sync.isSubscribed(playerIds[0], channelOId)
                            && oHeader != null && oHeader.subscriptionId() == oSub
                            && oHeader.typeCount() == 3 && oHeader.totalCount() == 10L && oHeader.revision() == 1L
                            && oInitialChunks.size() == 1
                            && chunksSequential(oInitialChunks, oSub, 0)
                            && singleRow(oInitialChunks.get(0), stoneType, 3L, null)
                            && last(oInitial, StorageSnapshotCompletePayload.class) == null,
                    passed, "subscribing to the oversized channel sends only the leading small row first because the huge row does not fit a chunk");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> oTick1 = p0.drain();
            List<StorageSnapshotChunkPayload> oTick1Chunks = new ArrayList<>();
            collect(oTick1, StorageSnapshotChunkPayload.class, oTick1Chunks);
            StorageSyncService.Subscription oSubState = subscriptions(sync).get(playerIds[0]);
            passed = check(oTick1Chunks.size() == 1
                            && chunksSequential(oTick1Chunks, oSub, 1)
                            && singleRow(oTick1Chunks.get(0), giantType, 5L, giantName)
                            && chunkWireBytes(server, oTick1Chunks) > StorageSyncService.SNAPSHOT_MAX_BYTES_PER_CHUNK
                            && last(oTick1, StorageSnapshotCompletePayload.class) == null
                            && oSubState != null && oSubState.phase == StorageSyncService.Subscription.Phase.SYNCING,
                    passed, "the oversized snapshot row travels alone in its own chunk above the 16 KiB packet target and defers the rest of the snapshot");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> oTick2 = p0.drain();
            List<StorageSnapshotChunkPayload> oTick2Chunks = new ArrayList<>();
            collect(oTick2, StorageSnapshotChunkPayload.class, oTick2Chunks);
            StorageSnapshotCompletePayload oComplete = last(oTick2, StorageSnapshotCompletePayload.class);
            passed = check(oTick2Chunks.size() == 1
                            && chunksSequential(oTick2Chunks, oSub, 2)
                            && singleRow(oTick2Chunks.get(0), emeraldType, 2L, null)
                            && oComplete != null && oComplete.subscriptionId() == oSub
                            && oComplete.totalEntries() == 3 && oComplete.revision() == 1L
                            && oSubState.phase == StorageSyncService.Subscription.Phase.SYNCED,
                    passed, "the next tick sends the trailing small row and completes the oversized snapshot with three total entries");

            // ---------- oversized delta row ----------
            long insertedGiant = channelO.ledger.insert(giantType, 1L, false);
            IntLongMap giantChanged = new IntLongMap();
            giantChanged.put(giantType, 1L);
            sync.onContentChanged(channelO, giantChanged);
            p0.drain();
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> oGiantDeltaPackets = p0.drain();
            List<StorageDeltaPayload> oGiantDeltas = new ArrayList<>();
            collect(oGiantDeltaPackets, StorageDeltaPayload.class, oGiantDeltas);
            StorageDeltaPayload oGiantDelta = oGiantDeltas.isEmpty() ? null : oGiantDeltas.get(0);
            passed = check(insertedGiant == 1L && channelO.ledger.getCount(giantType) == 6L
                            && channelO.ledger.totalCount() == 11L && channelO.ledger.revision() == 2L
                            && oGiantDeltas.size() == 1
                            && oGiantDelta.subscriptionId() == oSub
                            && oGiantDelta.baseRevision() == 1L && oGiantDelta.revision() == 2L
                            && oGiantDelta.deltas().size() == 1
                            && singleDeltaRow(oGiantDelta.deltas().get(0), giantType, 6L, giantName)
                            && wireBytes(server, StorageDeltaPayload.CODEC, oGiantDelta)
                                    > StorageSyncService.DELTA_MAX_BYTES_PER_PACKET,
                    passed, "an oversized delta row travels alone in a single-entry delta packet above 16 KiB with base 1 and revision 2");

            // ---------- content cleared: ignored variants and matching types ----------
            p0.drain();
            sync.onContentCleared(channelO, null);
            sync.onContentCleared(channelO, new int[0]);
            sync.onContentCleared(channelA, new int[]{stoneType, emeraldType});
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> ignoredCleared = p0.drain();
            StorageSyncService.Subscription clearedState = subscriptions(sync).get(playerIds[0]);
            passed = check(ignoredCleared.isEmpty()
                            && clearedState != null && clearedState.pending.isEmpty()
                            && clearedState.lastSentRevision == 2L && clearedState.phase == StorageSyncService.Subscription.Phase.SYNCED,
                    passed, "onContentCleared ignores null, empty and foreign-channel type lists without queueing a delta");

            sync.onContentCleared(channelO, new int[]{stoneType, emeraldType});
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> clearedPackets = p0.drain();
            List<StorageDeltaPayload> clearedDeltas = new ArrayList<>();
            collect(clearedPackets, StorageDeltaPayload.class, clearedDeltas);
            StorageDeltaPayload clearedDelta = clearedDeltas.isEmpty() ? null : clearedDeltas.get(0);
            boolean tombstonesOk = clearedDelta != null && clearedDelta.deltas().size() == 2;
            if (tombstonesOk) {
                DeltaEntry first = clearedDelta.deltas().get(0);
                DeltaEntry second = clearedDelta.deltas().get(1);
                tombstonesOk = first.typeId() == stoneType && first.newCount() == 0L && first.descriptor() == null
                        && second.typeId() == emeraldType && second.newCount() == 0L && second.descriptor() == null;
            }
            passed = check(clearedDeltas.size() == 1
                            && clearedDelta.subscriptionId() == oSub
                            && clearedDelta.baseRevision() == 2L && clearedDelta.revision() == 3L
                            && tombstonesOk,
                    passed, "onContentCleared queues the matching types only and the next tick emits one delta with two count-0 rows and no descriptors");
            sync.unsubscribe(p0.player);
            p0.drain();

            // ---------- subscription id exhaustion and wrap ----------
            FakeClient p1 = clients[1];
            FakeClient p2 = clients[2];
            p1.drain();
            sync.subscribe(p1.player, channelAId);
            List<Object> p1First = p1.drain();
            StorageHeaderPayload p1Header = last(p1First, StorageHeaderPayload.class);
            int firstWrappedId = sync.subscriptionIdOf(playerIds[1]);
            passed = check(firstWrappedId > 0 && sync.isSubscribed(playerIds[1], channelAId)
                            && p1Header != null && p1Header.subscriptionId() == firstWrappedId
                            && !p1Header.canManage() && p1Header.typeCount() == 1 && p1Header.totalCount() == 5L
                            && p1Header.revision() == 1L
                            && last(p1First, StorageWhitelistPayload.class) == null
                            && last(p1First, StorageSnapshotCompletePayload.class) != null,
                    passed, "a non-owner can subscribe to the public wrap channel before any id wrap");

            setIntField(NEXT_ID, sync, 0);
            p1.drain();
            sync.subscribe(p0.player, channelAId);
            List<Object> p0Wrapped = p0.drain();
            StorageHeaderPayload p0WrappedHeader = last(p0Wrapped, StorageHeaderPayload.class);
            List<Object> p1Dropped = p1.drain();
            int idFromZero = sync.subscriptionIdOf(playerIds[0]);
            passed = check(idFromZero == 1 && sync.isSubscribed(playerIds[0], channelAId)
                            && !sync.isSubscribed(playerIds[1], channelAId)
                            && p0WrappedHeader != null && p0WrappedHeader.subscriptionId() == 1
                            && "Boundary0".equals(p0WrappedHeader.ownerName())
                            && last(p0Wrapped, StorageWhitelistPayload.class) != null
                            && last(p0Wrapped, StorageSnapshotCompletePayload.class) != null
                            && p1Dropped.isEmpty() && last(p1Dropped, StorageClosedPayload.class) == null
                            && intField(NEXT_ID, sync) == 2,
                    passed, "with the counter at zero the next subscribe silently drops the live subscription, resets to id 1 and sends no closed packet to the dropped player");

            setIntField(NEXT_ID, sync, Integer.MAX_VALUE);
            p0.drain();
            sync.subscribe(p1.player, channelAId);
            List<Object> p1Max = p1.drain();
            StorageHeaderPayload p1MaxHeader = last(p1Max, StorageHeaderPayload.class);
            passed = check(sync.subscriptionIdOf(playerIds[1]) == Integer.MAX_VALUE
                            && sync.subscriptionIdOf(playerIds[0]) == 1
                            && sync.isSubscribed(playerIds[1], channelAId)
                            && sync.isSubscribed(playerIds[0], channelAId)
                            && p1MaxHeader != null && p1MaxHeader.subscriptionId() == Integer.MAX_VALUE
                            && last(p1Max, StorageSnapshotCompletePayload.class) != null
                            && intField(NEXT_ID, sync) == 0,
                    passed, "Integer.MAX_VALUE is handed out as a subscription id and the counter becomes the exhausted marker without dropping the other subscriber");

            p0.drain();
            p1.drain();
            sync.subscribe(p2.player, channelAId);
            List<Object> p2Wrap = p2.drain();
            StorageHeaderPayload p2WrapHeader = last(p2Wrap, StorageHeaderPayload.class);
            List<Object> p0DroppedMax = p0.drain();
            List<Object> p1DroppedMax = p1.drain();
            passed = check(sync.subscriptionIdOf(playerIds[2]) == 1
                            && sync.isSubscribed(playerIds[2], channelAId)
                            && !sync.isSubscribed(playerIds[0], channelAId)
                            && !sync.isSubscribed(playerIds[1], channelAId)
                            && p2WrapHeader != null && p2WrapHeader.subscriptionId() == 1
                            && last(p2Wrap, StorageSnapshotCompletePayload.class) != null
                            && p0DroppedMax.isEmpty() && p1DroppedMax.isEmpty()
                            && last(p0DroppedMax, StorageClosedPayload.class) == null
                            && last(p1DroppedMax, StorageClosedPayload.class) == null,
                    passed, "subscribing while the counter is exhausted drops both the max-id and id-1 subscriptions, reuses id 1 and notifies nobody with a closed packet");
            sync.unsubscribe(p2.player);
            p2.drain();

            // ---------- global soft cap round-robin between five subscribers ----------
            for (FakeClient client : clients) {
                client.drain();
            }
            setIntField(ROUND_ROBIN, sync, 0);
            for (FakeClient client : clients) {
                sync.subscribe(client.player, channelOId);
            }
            List<List<Object>> fairInitial = new ArrayList<>();
            for (FakeClient client : clients) {
                fairInitial.add(client.drain());
            }
            int[] fairSubIds = new int[5];
            Set<Integer> distinctSubIds = new HashSet<>();
            boolean initialChunksOk = true;
            boolean whitelistShapeOk = true;
            for (int i = 0; i < 5; i++) {
                fairSubIds[i] = sync.subscriptionIdOf(playerIds[i]);
                distinctSubIds.add(fairSubIds[i]);
                StorageHeaderPayload header = last(fairInitial.get(i), StorageHeaderPayload.class);
                List<StorageSnapshotChunkPayload> chunks = new ArrayList<>();
                collect(fairInitial.get(i), StorageSnapshotChunkPayload.class, chunks);
                StorageSyncService.Subscription state = subscriptions(sync).get(playerIds[i]);
                initialChunksOk &= sync.isSubscribed(playerIds[i], channelOId) && fairSubIds[i] != 0
                        && header != null && header.subscriptionId() == fairSubIds[i]
                        && header.typeCount() == 3 && header.totalCount() == 11L && header.revision() == 2L
                        && chunks.size() == 1 && chunksSequential(chunks, fairSubIds[i], 0)
                        && singleRow(chunks.get(0), stoneType, 3L, null)
                        && last(fairInitial.get(i), StorageSnapshotCompletePayload.class) == null
                        && state != null && state.phase == StorageSyncService.Subscription.Phase.SYNCING
                        && state.pending.isEmpty();
                StorageWhitelistPayload whitelist = last(fairInitial.get(i), StorageWhitelistPayload.class);
                if (i == 0) {
                    whitelistShapeOk &= header != null && header.canManage()
                            && whitelist != null && whitelist.entries().size() == 4;
                } else {
                    whitelistShapeOk &= header != null && !header.canManage() && whitelist == null;
                }
            }
            passed = check(initialChunksOk && whitelistShapeOk && distinctSubIds.size() == 5,
                    passed, "five subscribers on the oversized channel each start syncing with a distinct id and only the leading small chunk while the owner alone receives the whitelist");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<List<Object>> fairTick1 = new ArrayList<>();
            for (FakeClient client : clients) {
                fairTick1.add(client.drain());
            }
            boolean tick1ServedOk = true;
            for (int i = 0; i < 4; i++) {
                List<StorageSnapshotChunkPayload> chunks = new ArrayList<>();
                collect(fairTick1.get(i), StorageSnapshotChunkPayload.class, chunks);
                tick1ServedOk &= chunks.size() == 1 && chunksSequential(chunks, fairSubIds[i], 1)
                        && singleRow(chunks.get(0), giantType, 6L, giantName)
                        && chunkWireBytes(server, chunks) > StorageSyncService.SNAPSHOT_MAX_BYTES_PER_CHUNK
                        && last(fairTick1.get(i), StorageSnapshotCompletePayload.class) == null
                        && subscriptions(sync).get(playerIds[i]).phase == StorageSyncService.Subscription.Phase.SYNCING;
            }
            StorageSyncService.Subscription starved = subscriptions(sync).get(playerIds[4]);
            passed = check(tick1ServedOk && fairTick1.get(4).isEmpty() && starved != null
                            && starved.phase == StorageSyncService.Subscription.Phase.SYNCING && starved.cursor == 1,
                    passed, "the first tick charges the oversized chunk in full to subscribers 0-3 and the global budget is exhausted before subscriber 4 is reached");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            boolean tick2Ok = true;
            for (int i = 0; i < 4; i++) {
                List<Object> packets = clients[i].drain();
                List<StorageSnapshotChunkPayload> chunks = new ArrayList<>();
                collect(packets, StorageSnapshotChunkPayload.class, chunks);
                StorageSnapshotCompletePayload complete = last(packets, StorageSnapshotCompletePayload.class);
                tick2Ok &= chunks.size() == 1 && chunksSequential(chunks, fairSubIds[i], 2)
                        && singleRow(chunks.get(0), emeraldType, 2L, null)
                        && complete != null && complete.subscriptionId() == fairSubIds[i]
                        && complete.totalEntries() == 3 && complete.revision() == 2L
                        && last(packets, StorageDeltaPayload.class) == null
                        && subscriptions(sync).get(playerIds[i]).phase == StorageSyncService.Subscription.Phase.SYNCED;
            }
            List<Object> p4Tick2 = clients[4].drain();
            List<StorageSnapshotChunkPayload> p4Tick2Chunks = new ArrayList<>();
            collect(p4Tick2, StorageSnapshotChunkPayload.class, p4Tick2Chunks);
            StorageSyncService.Subscription p4State = subscriptions(sync).get(playerIds[4]);
            tick2Ok &= p4Tick2Chunks.size() == 1 && chunksSequential(p4Tick2Chunks, fairSubIds[4], 1)
                    && singleRow(p4Tick2Chunks.get(0), giantType, 6L, giantName)
                    && chunkWireBytes(server, p4Tick2Chunks) > StorageSyncService.SNAPSHOT_MAX_BYTES_PER_CHUNK
                    && last(p4Tick2, StorageSnapshotCompletePayload.class) == null
                    && p4State != null && p4State.phase == StorageSyncService.Subscription.Phase.SYNCING
                    && p4State.cursor == 2 && p4State.pending.isEmpty();
            passed = check(tick2Ok, passed, "the next tick starts at the previously starved subscriber 4, which sends only its oversized chunk, while subscribers 0-3 finish the trailing small row and completion");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> p4Tick3 = clients[4].drain();
            List<StorageSnapshotChunkPayload> p4Tick3Chunks = new ArrayList<>();
            collect(p4Tick3, StorageSnapshotChunkPayload.class, p4Tick3Chunks);
            StorageSnapshotCompletePayload p4Complete = last(p4Tick3, StorageSnapshotCompletePayload.class);
            boolean othersQuiet = true;
            for (int i = 0; i < 4; i++) {
                othersQuiet &= clients[i].drain().isEmpty();
            }
            passed = check(othersQuiet && p4Tick3Chunks.size() == 1
                            && chunksSequential(p4Tick3Chunks, fairSubIds[4], 2)
                            && singleRow(p4Tick3Chunks.get(0), emeraldType, 2L, null)
                            && p4Complete != null && p4Complete.subscriptionId() == fairSubIds[4]
                            && p4Complete.totalEntries() == 3 && p4Complete.revision() == 2L
                            && p4State.phase == StorageSyncService.Subscription.Phase.SYNCED
                            && p4State.pending.isEmpty(),
                    passed, "a third tick sends the trailing small row and completion to subscriber 4 only, leaving all five snapshots settled at revision 2");

            long insertedGiant2 = channelO.ledger.insert(giantType, 1L, false);
            IntLongMap giantChanged2 = new IntLongMap();
            giantChanged2.put(giantType, 1L);
            sync.onContentChanged(channelO, giantChanged2);
            for (FakeClient client : clients) {
                client.drain();
            }
            setIntField(ROUND_ROBIN, sync, 0);
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            boolean deltaTickAOk = insertedGiant2 == 1L && channelO.ledger.getCount(giantType) == 7L;
            for (int i = 0; i < 5; i++) {
                List<StorageDeltaPayload> deltas = new ArrayList<>();
                collect(clients[i].drain(), StorageDeltaPayload.class, deltas);
                if (i < 4) {
                    StorageDeltaPayload delta = deltas.size() == 1 ? deltas.get(0) : null;
                    StorageSyncService.Subscription state = subscriptions(sync).get(playerIds[i]);
                    deltaTickAOk &= delta != null && delta.subscriptionId() == fairSubIds[i]
                            && delta.baseRevision() == 2L && delta.revision() == 3L
                            && delta.deltas().size() == 1
                            && singleDeltaRow(delta.deltas().get(0), giantType, 7L, giantName)
                            && wireBytes(server, StorageDeltaPayload.CODEC, delta)
                                    > StorageSyncService.DELTA_MAX_BYTES_PER_PACKET
                            && state != null && state.pending.isEmpty() && state.lastSentRevision == 3L;
                } else {
                    StorageSyncService.Subscription state = subscriptions(sync).get(playerIds[4]);
                    deltaTickAOk &= deltas.isEmpty() && state != null && state.pending.size() == 1
                            && state.lastSentRevision == 2L;
                }
            }
            passed = check(deltaTickAOk, passed, "after all snapshots settle, the first oversized delta tick serves subscribers 0-3 with revision 2 -> 3 and leaves subscriber 4 pending at revision 2");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<List<StorageDeltaPayload>> fairDeltaB = new ArrayList<>();
            for (FakeClient client : clients) {
                List<StorageDeltaPayload> deltas = new ArrayList<>();
                collect(client.drain(), StorageDeltaPayload.class, deltas);
                fairDeltaB.add(deltas);
            }
            StorageDeltaPayload p4Delta = fairDeltaB.get(4).size() == 1 ? fairDeltaB.get(4).get(0) : null;
            passed = check(p4Delta != null && p4Delta.subscriptionId() == fairSubIds[4]
                            && p4Delta.baseRevision() == 2L && p4Delta.revision() == 3L
                            && p4Delta.deltas().size() == 1
                            && singleDeltaRow(p4Delta.deltas().get(0), giantType, 7L, giantName)
                            && fairDeltaB.get(0).isEmpty() && fairDeltaB.get(1).isEmpty()
                            && fairDeltaB.get(2).isEmpty() && fairDeltaB.get(3).isEmpty()
                            && subscriptions(sync).get(playerIds[3]).pending.isEmpty()
                            && subscriptions(sync).get(playerIds[4]).pending.isEmpty()
                            && subscriptions(sync).get(playerIds[3]).lastSentRevision == 3L
                            && subscriptions(sync).get(playerIds[4]).lastSentRevision == 3L,
                    passed, "the following tick serves the previously starved subscriber 4 with base 2 -> 3, and the already-served 0-3 get nothing");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            boolean quiet = true;
            for (FakeClient client : clients) {
                quiet &= client.drain().isEmpty();
            }
            passed = check(quiet, passed, "once every pending oversized row is delivered a further tick sends no packets");

            LOG.info("[sync-boundary-probe] sync boundary smoke PASS assertions={} heavyTicks={}", passed, heavyTicks);
        } catch (Throwable failure) {
            LOG.error("[sync-boundary-probe] sync boundary smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                for (int i = 0; i < clients.length; i++) {
                    if (clients[i] != null) {
                        sync.unsubscribe(clients[i].player);
                        clients[i].close();
                        if (registeredByUuid != null) {
                            registeredByUuid.remove(playerIds[i]);
                        }
                        removeCaches(server, playerIds[i]);
                    }
                }
                if (savedCursor != null) {
                    setIntField(ROUND_ROBIN, sync, savedCursor);
                }
                if (savedNextId != null) {
                    setIntField(NEXT_ID, sync, savedNextId);
                }
                data.channels.remove(channelHId);
                data.channels.remove(channelOId);
                data.channels.remove(channelAId);
                data.drives.remove(driveHId);
                data.drives.remove(driveOId);
                data.drives.remove(driveWId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[sync-boundary-probe] sync boundary smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[sync-boundary-probe] sync boundary smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot access " + type.getSimpleName() + "." + name, failure);
        }
    }

    private static int intField(Field field, Object target) {
        try {
            return field.getInt(target);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void setIntField(Field field, Object target, int value) {
        try {
            field.setInt(target, value);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, StorageSyncService.Subscription> subscriptions(StorageSyncService sync) {
        try {
            return (Map<UUID, StorageSyncService.Subscription>) SUBSCRIPTIONS.get(sync);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static boolean hasCustomName(ItemStack stack, String expected) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && expected.equals(customName.getString());
    }

    /** True when the chunk holds exactly one row with the given type, count and (optional) custom name. */
    private static boolean singleRow(StorageSnapshotChunkPayload chunk, int typeId, long count, String customName) {
        if (chunk == null || chunk.entries().size() != 1) {
            return false;
        }
        TypeEntry entry = chunk.entries().get(0);
        if (entry.typeId() != typeId || entry.count() != count || entry.descriptor() == null
                || entry.descriptor().getCount() != 1) {
            return false;
        }
        if (customName == null) {
            return entry.descriptor().get(DataComponents.CUSTOM_NAME) == null;
        }
        return hasCustomName(entry.descriptor(), customName);
    }

    private static boolean singleDeltaRow(DeltaEntry entry, int typeId, long newCount, String customName) {
        return entry != null && entry.typeId() == typeId && entry.newCount() == newCount
                && hasCustomName(entry.descriptor(), customName)
                && entry.descriptor().getCount() == 1;
    }

    private static boolean chunksSequential(List<StorageSnapshotChunkPayload> chunks, int subscriptionId,
                                            int expectedFirstSequence) {
        for (int i = 0; i < chunks.size(); i++) {
            StorageSnapshotChunkPayload chunk = chunks.get(i);
            if (chunk.subscriptionId() != subscriptionId
                    || chunk.sequence() != expectedFirstSequence + i
                    || chunk.entries().isEmpty()
                    || chunk.entries().size() > StorageSyncService.SNAPSHOT_MAX_ENTRIES_PER_CHUNK) {
                return false;
            }
        }
        return true;
    }

    private static boolean allHeavySeen(Set<Integer> seen, int[] heavyTypeIds) {
        for (int typeId : heavyTypeIds) {
            if (!seen.contains(typeId)) {
                return false;
            }
        }
        return true;
    }

    private static <T> int wireBytes(MinecraftServer server, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess(),
                ConnectionType.NEOFORGE);
        try {
            codec.encode(buf, value);
            return buf.writerIndex();
        } finally {
            buf.release();
        }
    }

    private static int chunkWireBytes(MinecraftServer server, List<StorageSnapshotChunkPayload> chunks) {
        int total = 0;
        for (StorageSnapshotChunkPayload chunk : chunks) {
            total += wireBytes(server, StorageSnapshotChunkPayload.CODEC, chunk);
        }
        return total;
    }

    private static void removeCaches(MinecraftServer server, UUID playerId) {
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

    private static <T> void collect(List<Object> packets, Class<T> type, List<T> out) {
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                out.add(type.cast(custom.payload()));
            }
        }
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
        LOG.info("[sync-boundary-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }

    private static final class FakeClient {
        final ServerPlayer player;
        final EmbeddedChannel channel;

        private FakeClient(MinecraftServer server, ServerLevel level, UUID id, String name) throws Exception {
            GameProfile profile = new GameProfile(id, name);
            this.player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            this.player.setPos(8.5D, 120.0D, 8.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, this.channel);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, this.player,
                    CommonListenerCookie.createInitial(profile, false));
        }

        List<Object> drain() {
            this.channel.runPendingTasks();
            List<Object> packets = new ArrayList<>();
            Object message;
            while ((message = this.channel.readOutbound()) != null) {
                packets.add(message);
            }
            return packets;
        }

        void close() {
            this.channel.close();
        }
    }
}
