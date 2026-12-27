package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.client.storage.StorageClientState;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.TypeEntry;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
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
import java.util.Set;
import java.util.UUID;

/**
 * Development-only bridge probe between the real server sync stream and the pure client-side data
 * model {@link StorageClientState}. Fake players receive genuine outbound storage payloads through
 * an EmbeddedChannel; the probe dispatches those payload objects to the state exactly like
 * {@code StorageClient} does (header resets, chunk/complete/delta with resync feedback, whitelist,
 * meta, closed) and asserts the resulting rows, view order, revisions and phases:
 * <ul>
 *   <li>a small snapshot settles the state with exact rows, revision, whitelist and COUNT_DESC view;</li>
 *   <li>deltas update an existing row, add a brand new row and remove a tombstoned row while keeping
 *       the derived counts and view in sync;</li>
 *   <li>a revision gap flags resync; stale chunks of the dead stream are ignored; a real resubscribe
 *       rebuilds the state from the current ledger;</li>
 *   <li>a server-initiated snapshot restart (pending overflow) is followed: the new Header clears the
 *       partially received rows and sequence counter, old-stream chunks stay ignored, and the stream
 *       completes under the new id before a further delta lands.</li>
 * </ul>
 * Only the state model is exercised: no screen, font, rendering or client network bridge is loaded.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ClientStateSyncRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/client-state-probe");
    private static final int HEAVY_COUNT = 160;
    private static final int HEAVY_NAME_PADDING = 400;
    private ClientStateSyncRuntimeProbe() {}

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
        UUID playerId = UUID.nameUUIDFromBytes("superbia-client-state-player".getBytes(StandardCharsets.UTF_8));
        UUID memberId = UUID.nameUUIDFromBytes("superbia-client-state-member".getBytes(StandardCharsets.UTF_8));
        UUID channelSId = UUID.randomUUID();
        UUID channelHId = UUID.randomUUID();
        UUID driveSId = UUID.randomUUID();
        UUID driveHId = UUID.randomUUID();
        FakeClient fake = null;
        Map<UUID, ServerPlayer> registeredByUuid = null;
        int passed = 0;
        try {
            LOG.info("[client-state-probe] client state sync bridge smoke begin");

            // ---------- fixture: small channel (diamond 10, emerald 5, stone 2) ----------
            ChannelRecord channelS = data.createChannel(channelSId, "client-small", playerId);
            channelS.mode = AccessMode.PRIVATE;
            channelS.whitelist.add(memberId);
            DriveLedger driveS = data.getOrCreateDrive(driveSId, null);
            int diamondType = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldType = data.types.intern(new ItemStack(Items.EMERALD));
            int stoneType = data.types.intern(new ItemStack(Items.STONE));
            driveS.add(diamondType, 10L);
            driveS.add(emeraldType, 5L);
            driveS.add(stoneType, 2L);
            if (!channelS.ledger.mount(0, driveS)) {
                throw new AssertionError("channelS drive mount failed");
            }

            // ---------- fixture: heavy channel with medium custom-name rows ----------
            ChannelRecord channelH = data.createChannel(channelHId, "client-heavy", playerId);
            channelH.mode = AccessMode.PRIVATE;
            DriveLedger driveH = data.getOrCreateDrive(driveHId, null);
            int[] heavyTypeIds = new int[HEAVY_COUNT];
            long[] heavyCounts = new long[HEAVY_COUNT];
            String[] heavyNames = new String[HEAVY_COUNT];
            for (int i = 0; i < HEAVY_COUNT; i++) {
                String name = "ch-" + i + "-" + "q".repeat(HEAVY_NAME_PADDING);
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
            data.knownNames.put(playerId, "ClientState0");
            data.knownNames.put(memberId, "Member");

            fake = new FakeClient(server, level, playerId, "ClientState0");
            Field byUuidField = PlayerList.class.getDeclaredField("playersByUUID");
            byUuidField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, ServerPlayer> byUuid = (Map<UUID, ServerPlayer>) byUuidField.get(server.getPlayerList());
            registeredByUuid = byUuid;
            byUuid.put(playerId, fake.player);
            long expectedHeavyTotal = (long) HEAVY_COUNT * (HEAVY_COUNT + 1L) / 2L;
            passed = check(server.getPlayerList().getPlayer(playerId) == fake.player
                            && channelS.ledger.typeCount() == 3 && channelS.ledger.totalCount() == 17L
                            && channelS.ledger.revision() == 1L
                            && channelH.ledger.typeCount() == HEAVY_COUNT
                            && channelH.ledger.totalCount() == expectedHeavyTotal
                            && channelH.ledger.revision() == 1L
                            && diamondType != emeraldType && emeraldType != stoneType,
                    passed, "fake player is registered and the small and heavy channels carry their drive ledgers");

            StorageClientState client = new StorageClientState();
            client.setSortMode(StorageClientState.SortMode.COUNT_DESC);

            // ---------- A: small snapshot settles the client state ----------
            fake.drain();
            sync.subscribe(fake.player, channelSId);
            List<Object> sInitial = fake.drain();
            boolean sInitialResync = feed(client, sInitial);
            int sSub = sync.subscriptionIdOf(playerId);
            boolean initialRowsOk = client.rows.size() == 3
                    && rowIs(client.rows.get(diamondType), diamondType, 10L, Items.DIAMOND, null)
                    && rowIs(client.rows.get(emeraldType), emeraldType, 5L, Items.EMERALD, null)
                    && rowIs(client.rows.get(stoneType), stoneType, 2L, Items.STONE, null);
            passed = check(!sInitialResync && sSub != 0 && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.isSynced() && channelSId.equals(client.currentChannelId)
                            && client.subscriptionId == sSub && client.localRevision == 1L
                            && client.expectedChunkSeq == 1 && client.totalEntries == 3 && client.receivedEntries == 3
                            && initialRowsOk && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 17L
                            && client.header != null && client.header.subscriptionId() == sSub
                            && "client-small".equals(client.header.name())
                            && "ClientState0".equals(client.header.ownerName()) && client.header.canManage()
                            && client.header.typeCount() == 3 && client.header.totalCount() == 17L
                            && client.header.revision() == 1L
                            && client.whitelist.size() == 1 && memberId.equals(client.whitelist.get(0).id())
                            && "Member".equals(client.whitelist.get(0).name())
                            && viewOrder(client, diamondType, emeraldType, stoneType)
                            && channelS.ledger.revision() == 1L,
                    passed, "a real subscribe stream settles StorageClientState: SYNCED with exact rows, revision 1, whitelist names and COUNT_DESC view");

            // ---------- B: delta updates an existing row ----------
            long addedDiamond = channelS.ledger.insert(diamondType, 5L, false);
            IntLongMap diamondChanged = new IntLongMap();
            diamondChanged.put(diamondType, 1L);
            manager.afterContentMutation(channelS, diamondChanged);
            List<Object> quietAfterChange = fake.drain();
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> d1Packets = fake.drain();
            StorageDeltaPayload d1Delta = last(d1Packets, StorageDeltaPayload.class);
            boolean d1Resync = feed(client, d1Packets);
            passed = check(addedDiamond == 5L && channelS.ledger.getCount(diamondType) == 15L
                            && channelS.ledger.totalCount() == 22L && channelS.ledger.revision() == 2L
                            && quietAfterChange.isEmpty()
                            && d1Delta != null && d1Delta.subscriptionId() == sSub
                            && d1Delta.baseRevision() == 1L && d1Delta.revision() == 2L
                            && d1Delta.deltas().size() == 1
                            && !d1Resync && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 2L
                            && rowIs(client.rows.get(diamondType), diamondType, 15L, Items.DIAMOND, null)
                            && "15".equals(client.rows.get(diamondType).formattedCount)
                            && client.rows.get(emeraldType).count == 5L && client.rows.get(stoneType).count == 2L
                            && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 22L
                            && viewOrder(client, diamondType, emeraldType, stoneType),
                    passed, "a revision 1 -> 2 delta updates the existing diamond row to 15 with formatted count and COUNT_DESC view intact");

            // ---------- C: delta adds a brand new row ----------
            int goldType = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            long addedGold = channelS.ledger.insert(goldType, 7L, false);
            IntLongMap goldChanged = new IntLongMap();
            goldChanged.put(goldType, 1L);
            manager.afterContentMutation(channelS, goldChanged);
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> d2Packets = fake.drain();
            StorageDeltaPayload d2Delta = last(d2Packets, StorageDeltaPayload.class);
            boolean d2Resync = feed(client, d2Packets);
            passed = check(addedGold == 7L && channelS.ledger.getCount(goldType) == 7L
                            && channelS.ledger.typeCount() == 4 && channelS.ledger.totalCount() == 29L
                            && channelS.ledger.revision() == 3L
                            && d2Delta != null && d2Delta.baseRevision() == 2L && d2Delta.revision() == 3L
                            && !d2Resync && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 3L && client.rows.size() == 4
                            && rowIs(client.rows.get(goldType), goldType, 7L, Items.GOLD_INGOT, null)
                            && client.rows.get(diamondType).count == 15L
                            && client.rows.get(emeraldType).count == 5L && client.rows.get(stoneType).count == 2L
                            && client.derivedTypeCount() == 4 && client.derivedTotalCount() == 29L
                            && viewOrder(client, diamondType, goldType, emeraldType, stoneType),
                    passed, "a delta for an unseen type creates the gold row with its descriptor and slots it between diamond and emerald in the view");

            // ---------- D: tombstone removes a row ----------
            long extractedEmerald = channelS.ledger.extract(emeraldType, 5L, false);
            IntLongMap emeraldChanged = new IntLongMap();
            emeraldChanged.put(emeraldType, 1L);
            manager.afterContentMutation(channelS, emeraldChanged);
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> d3Packets = fake.drain();
            StorageDeltaPayload d3Delta = last(d3Packets, StorageDeltaPayload.class);
            boolean d3Resync = feed(client, d3Packets);
            DeltaEntry d3Entry = d3Delta != null && d3Delta.deltas().size() == 1 ? d3Delta.deltas().get(0) : null;
            passed = check(extractedEmerald == 5L && channelS.ledger.getCount(emeraldType) == 0L
                            && channelS.ledger.typeCount() == 3 && channelS.ledger.totalCount() == 24L
                            && channelS.ledger.revision() == 4L
                            && d3Delta != null && d3Delta.baseRevision() == 3L && d3Delta.revision() == 4L
                            && d3Entry != null && d3Entry.typeId() == emeraldType
                            && d3Entry.newCount() == 0L && d3Entry.descriptor() == null
                            && !d3Resync && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 4L && client.rows.size() == 3
                            && !client.rows.containsKey(emeraldType)
                            && client.rows.get(diamondType).count == 15L && client.rows.get(goldType).count == 7L
                            && client.rows.get(stoneType).count == 2L
                            && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 24L
                            && viewOrder(client, diamondType, goldType, stoneType)
                            && client.view().size() == 3,
                    passed, "a count-0 tombstone delta removes the emerald row and keeps the remaining three rows, derived totals and view exact");

            // ---------- E: revision gap flags resync; stale old-stream chunks are ignored ----------
            StorageDeltaPayload skewed = new StorageDeltaPayload(client.subscriptionId, client.localRevision + 1L,
                    client.localRevision + 2L, List.of());
            boolean skewResync = client.onDelta(skewed);
            StorageSnapshotChunkPayload oldChunk = firstChunk(sInitial);
            boolean staleChunkResync = client.onChunk(oldChunk);
            passed = check(skewResync && !staleChunkResync
                            && client.phase == StorageClientState.SyncPhase.WAITING_HEADER && !client.isSynced()
                            && client.localRevision == 4L && client.rows.size() == 3 && client.receivedEntries == 3
                            && client.subscriptionId == sSub && oldChunk != null,
                    passed, "a delta whose base revision skips ahead flags resync and leaves the rows for the next header, while a stale chunk in WAITING_HEADER is ignored");

            // ---------- F: real resubscribe rebuilds the state from the current ledger ----------
            fake.drain();
            sync.subscribe(fake.player, channelSId);
            List<Object> sResub = fake.drain();
            boolean sResubResync = feed(client, sResub);
            int sSub2 = sync.subscriptionIdOf(playerId);
            passed = check(sSub2 != 0 && sSub2 != sSub && !sResubResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED && client.isSynced()
                            && channelSId.equals(client.currentChannelId) && client.subscriptionId == sSub2
                            && client.localRevision == 4L && client.expectedChunkSeq == 1
                            && client.totalEntries == 3 && client.receivedEntries == 3
                            && client.rows.size() == 3 && !client.rows.containsKey(emeraldType)
                            && rowIs(client.rows.get(diamondType), diamondType, 15L, Items.DIAMOND, null)
                            && rowIs(client.rows.get(goldType), goldType, 7L, Items.GOLD_INGOT, null)
                            && rowIs(client.rows.get(stoneType), stoneType, 2L, Items.STONE, null)
                            && client.derivedTotalCount() == 24L
                            && client.header != null && client.header.subscriptionId() == sSub2
                            && client.header.revision() == 4L && client.header.totalCount() == 24L
                            && client.whitelist.size() == 1 && viewOrder(client, diamondType, goldType, stoneType),
                    passed, "resubscribing under a new id rebuilds the state as SYNCED at revision 4 with the tombstoned emerald row gone");

            // ---------- G: old-stream delta is ignored by the new subscription ----------
            boolean staleDeltaResync = feed(client, d3Packets);
            passed = check(!staleDeltaResync && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.subscriptionId == sSub2 && client.localRevision == 4L
                            && client.rows.size() == 3 && client.rows.get(diamondType).count == 15L
                            && client.derivedTotalCount() == 24L,
                    passed, "a delta carrying the dead subscription id is ignored and cannot move the new stream's revision or rows");

            // ---------- H: server closed packet resets the state ----------
            sync.onClosed(channelSId, ClosedReason.DELETED);
            List<Object> closedPackets = fake.drain();
            StorageClosedPayload closedPayload = last(closedPackets, StorageClosedPayload.class);
            boolean closedResync = feed(client, closedPackets);
            passed = check(closedPayload != null && channelSId.equals(closedPayload.channelId())
                            && closedPayload.reason() == ClosedReason.DELETED.ordinal()
                            && !closedResync && client.phase == StorageClientState.SyncPhase.IDLE
                            && client.currentChannelId == null && client.header == null
                            && client.subscriptionId == -1 && client.localRevision == 0L
                            && client.rows.isEmpty() && client.view().isEmpty() && client.whitelist.isEmpty()
                            && client.expectedChunkSeq == 0 && client.totalEntries == 0 && client.receivedEntries == 0
                            && client.filter.isEmpty()
                            && !sync.isSubscribed(playerId, channelSId),
                    passed, "a DELETED closed payload resets the client state to IDLE with cleared rows, header, whitelist and counters");

            // ---------- I: heavy snapshot first partially received ----------
            fake.drain();
            sync.subscribe(fake.player, channelHId);
            List<Object> hFirst = fake.drain();
            boolean hFirstResync = feed(client, hFirst);
            int hSubOld = sync.subscriptionIdOf(playerId);
            int hFirstChunks = chunkCount(hFirst);
            int hFirstRows = rowCount(hFirst);
            StorageSnapshotChunkPayload oldHeavyChunk = firstChunk(hFirst);
            passed = check(hSubOld != 0 && !hFirstResync && client.phase == StorageClientState.SyncPhase.SYNCING
                            && channelHId.equals(client.currentChannelId) && client.subscriptionId == hSubOld
                            && client.localRevision == 1L && client.totalEntries == HEAVY_COUNT
                            && client.expectedChunkSeq == hFirstChunks && client.receivedEntries == hFirstRows
                            && client.rows.size() == hFirstRows && hFirstRows > 0 && hFirstRows < HEAVY_COUNT
                            && oldHeavyChunk != null && client.header != null
                            && client.header.subscriptionId() == hSubOld && "client-heavy".equals(client.header.name())
                            && client.header.canManage(),
                    passed, "the first part of the heavy snapshot leaves the client state SYNCING with only the rows received so far");

            // ---------- J: overflow restart is followed; old-stream chunk ignored ----------
            IntLongMap overflow = new IntLongMap();
            for (int i = 0; i <= StorageSyncService.MAX_PENDING_SYNCING; i++) {
                overflow.put(i, 1L);
            }
            sync.onContentChanged(channelH, overflow);
            List<Object> hRestart = fake.drain();
            int hRestartChunks = chunkCount(hRestart);
            int hRestartRows = rowCount(hRestart);
            StorageHeaderPayload hRestartHeader = last(hRestart, StorageHeaderPayload.class);
            boolean hRestartResync = feed(client, hRestart);
            int hSubNew = sync.subscriptionIdOf(playerId);
            int rowsAfterRestart = client.rows.size();
            int receivedAfterRestart = client.receivedEntries;
            int expectedSeqAfterRestart = client.expectedChunkSeq;
            boolean staleHeavyChunkResync = client.onChunk(oldHeavyChunk);
            passed = check(hSubNew != 0 && hSubNew != hSubOld && !hRestartResync
                            && hRestartHeader != null && hRestartHeader.subscriptionId() == hSubNew
                            && client.phase == StorageClientState.SyncPhase.SYNCING
                            && client.subscriptionId == hSubNew && client.localRevision == 1L
                            && client.totalEntries == HEAVY_COUNT
                            && hRestartChunks > 0 && hRestartRows > 0 && hRestartRows < HEAVY_COUNT
                            && receivedAfterRestart == hRestartRows && rowsAfterRestart == hRestartRows
                            && expectedSeqAfterRestart == hRestartChunks
                            && !staleHeavyChunkResync && client.rows.size() == rowsAfterRestart
                            && client.receivedEntries == receivedAfterRestart
                            && client.expectedChunkSeq == expectedSeqAfterRestart
                            && client.subscriptionId == hSubNew
                            && client.header != null && client.header.subscriptionId() == hSubNew,
                    passed, "a server-initiated restart Header clears the partial rows and sequence counter, and a late chunk from the old stream is ignored");

            // ---------- K: heavy snapshot completes under the new id ----------
            boolean tickResync = false;
            int heavyTicks = 0;
            int totalHeavyChunks = hRestartChunks;
            while (client.phase != StorageClientState.SyncPhase.SYNCED && heavyTicks < 20) {
                StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
                heavyTicks++;
                List<Object> packets = fake.drain();
                totalHeavyChunks += chunkCount(packets);
                tickResync |= feed(client, packets);
            }
            boolean heavyRowsOk = client.rows.size() == HEAVY_COUNT;
            for (int i = 0; i < HEAVY_COUNT && heavyRowsOk; i++) {
                heavyRowsOk = rowIs(client.rows.get(heavyTypeIds[i]), heavyTypeIds[i], heavyCounts[i],
                        Items.DIAMOND, heavyNames[i]);
            }
            passed = check(!tickResync && client.phase == StorageClientState.SyncPhase.SYNCED && client.isSynced()
                            && heavyTicks >= 1 && heavyTicks < 20
                            && client.subscriptionId == hSubNew && client.localRevision == 1L
                            && client.totalEntries == HEAVY_COUNT && client.receivedEntries == HEAVY_COUNT
                            && client.expectedChunkSeq == totalHeavyChunks && heavyRowsOk
                            && client.derivedTypeCount() == HEAVY_COUNT
                            && client.derivedTotalCount() == expectedHeavyTotal
                            && client.header != null && client.header.subscriptionId() == hSubNew
                            && client.header.typeCount() == HEAVY_COUNT
                            && client.header.totalCount() == expectedHeavyTotal
                            && client.header.revision() == 1L && client.view().size() == HEAVY_COUNT
                            && sync.isSubscribed(playerId, channelHId),
                    passed, "following the restarted stream across ticks yields SYNCED with all 160 heavy rows, exact counts and names, revision 1 and a 160-row view");

            // ---------- L: delta after the restart lands on the settled state ----------
            int heavyDeltaType = heavyTypeIds[0];
            long addedHeavy = channelH.ledger.insert(heavyDeltaType, 10L, false);
            IntLongMap heavyChanged = new IntLongMap();
            heavyChanged.put(heavyDeltaType, 1L);
            manager.afterContentMutation(channelH, heavyChanged);
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> hDeltaPackets = fake.drain();
            StorageDeltaPayload hDelta = last(hDeltaPackets, StorageDeltaPayload.class);
            boolean hDeltaResync = feed(client, hDeltaPackets);
            DeltaEntry hDeltaEntry = hDelta != null && hDelta.deltas().size() == 1 ? hDelta.deltas().get(0) : null;
            passed = check(addedHeavy == 10L && channelH.ledger.getCount(heavyDeltaType) == 11L
                            && channelH.ledger.totalCount() == expectedHeavyTotal + 10L
                            && channelH.ledger.revision() == 2L
                            && hDelta != null && hDelta.subscriptionId() == hSubNew
                            && hDelta.baseRevision() == 1L && hDelta.revision() == 2L
                            && hDeltaEntry != null && hDeltaEntry.typeId() == heavyDeltaType
                            && hDeltaEntry.newCount() == 11L
                            && hDeltaEntry.descriptor() != null && hasCustomName(hDeltaEntry.descriptor(), heavyNames[0])
                            && !hDeltaResync && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 2L
                            && rowIs(client.rows.get(heavyDeltaType), heavyDeltaType, 11L, Items.DIAMOND, heavyNames[0])
                            && "11".equals(client.rows.get(heavyDeltaType).formattedCount)
                            && client.derivedTotalCount() == expectedHeavyTotal + 10L
                            && client.derivedTypeCount() == HEAVY_COUNT && client.view().size() == HEAVY_COUNT,
                    passed, "after the restart a revision 1 -> 2 delta updates the first heavy row to 11 while its custom name and the 160-row view survive");

            LOG.info("[client-state-probe] client state sync bridge smoke PASS assertions={} heavyTicks={}", passed, heavyTicks);
        } catch (Throwable failure) {
            LOG.error("[client-state-probe] client state sync bridge smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (fake != null) {
                    sync.unsubscribe(fake.player);
                    fake.close();
                    removeCaches(server, playerId);
                }
                if (registeredByUuid != null) {
                    registeredByUuid.remove(playerId);
                    registeredByUuid.remove(memberId);
                }
                data.channels.remove(channelSId);
                data.channels.remove(channelHId);
                data.drives.remove(driveSId);
                data.drives.remove(driveHId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[client-state-probe] client state sync bridge smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[client-state-probe] client state sync bridge smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    /**
     * Mirrors {@code StorageClient}'s dispatch of storage state payloads into the shared state model
     * (header resets, chunk/complete/delta with resync feedback, whitelist, meta, closed). Returns true
     * when any of chunk/complete/delta asked the bridge to resubscribe.
     */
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

    private static boolean hasCustomName(ItemStack stack, String expected) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && expected.equals(customName.getString());
    }

    private static boolean rowIs(StorageClientState.Row row, int typeId, long count, Item item, String customName) {
        if (row == null || row.typeId != typeId || row.count != count || row.descriptor == null
                || row.descriptor.isEmpty() || !row.descriptor.is(item) || row.descriptor.getCount() != 1
                || row.formattedCount == null || row.plainName == null || row.plainName.isEmpty()
                || row.searchKey == null || row.searchEntry == null
                || !StorageClientState.formatCount(count).equals(row.formattedCount)) {
            return false;
        }
        return customName == null
                ? row.descriptor.get(DataComponents.CUSTOM_NAME) == null
                : hasCustomName(row.descriptor, customName);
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

    private static int chunkCount(List<Object> packets) {
        int count = 0;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof StorageSnapshotChunkPayload) {
                count++;
            }
        }
        return count;
    }

    private static int rowCount(List<Object> packets) {
        int count = 0;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof StorageSnapshotChunkPayload chunk) {
                count += chunk.entries().size();
            }
        }
        return count;
    }

    private static StorageSnapshotChunkPayload firstChunk(List<Object> packets) {
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof StorageSnapshotChunkPayload chunk) {
                return chunk;
            }
        }
        return null;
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[client-state-probe] PASS {} {}", passed + 1, description);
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
