package com.superbia.storage;

import com.superbia.storage.core.DeltaQueue;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageCodecs;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.TypeEntry;
import com.superbia.storage.net.WhitelistEntry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Subscription and streaming sync service (server main thread only).
 *
 * <p>Each player has at most one subscription. A subscription starts by freezing the channel totals
 * at {@code anchorRevision} and streaming them as snapshot chunks; changes that happen meanwhile are
 * merged per type into {@link DeltaQueue pending} (tombstones with count {@code 0} allowed). Once the
 * snapshot is complete, pending entries are flushed as delta packets whose revision increases by
 * exactly one per packet.</p>
 *
 * <p>Throughput is budgeted in accounted payload bytes. Each row is measured with its real wire
 * encoding ({@link SyncEntryMeter}); a packet is charged a fixed header reserve plus its measured
 * rows, so the actual payload never exceeds the accounted bytes. Limits: 128 rows and roughly
 * 16 KiB per packet, 32 KiB per subscriber per tick, and a 128 KiB global soft cap per tick shared
 * round-robin between subscribers. A single row larger than a packet budget is sent alone and
 * charged in full; only such a packet (or the tick containing it) may exceed its budget.</p>
 */
public final class StorageSyncService {
    public static final int SNAPSHOT_MAX_ENTRIES_PER_CHUNK = StorageCodecs.MAX_ENTRIES_PER_PACKET;
    public static final int SNAPSHOT_MAX_BYTES_PER_CHUNK = 16384;
    public static final int SNAPSHOT_BYTES_PER_TICK = 32768;
    public static final int DELTA_MAX_ENTRIES_PER_PACKET = StorageCodecs.MAX_ENTRIES_PER_PACKET;
    public static final int DELTA_MAX_BYTES_PER_PACKET = 16384;
    public static final int DELTA_BYTES_PER_TICK = 32768;
    public static final int GLOBAL_BYTES_PER_TICK_SOFT_CAP = 131072;
    public static final int MAX_PENDING_SYNCING = 4096;
    /**
     * Upper bound for a packet header: subscription id, sequence, entry count and delta revision
     * varlongs. Charged per packet so accounted bytes are never below the real payload length.
     */
    private static final int PACKET_HEADER_RESERVE = 32;

    private final StorageManager manager;
    private final Map<UUID, Subscription> subscriptions = new LinkedHashMap<>();
    private int nextSubscriptionId = 1;
    /** Index in the current subscription order where the next tick's global-budget rotation starts. */
    private int roundRobinCursor;
    /** Lazily created scratch buffer owner for exact row measurement; released in {@link #resetAll()}. */
    private SyncEntryMeter meter;

    StorageSyncService(StorageManager manager) {
        this.manager = manager;
    }

    public int activeSubscriptionCount() {
        return this.subscriptions.size();
    }

    // ------------------------------------------------------------------ subscription model

    /** Server-side state of one player's subscription. */
    public static final class Subscription {
        public enum Phase { SYNCING, SYNCED }

        public int id;
        public final UUID playerId;
        public final UUID channelId;
        public Phase phase = Phase.SYNCING;
        public int[] snapIds = new int[0];
        public long[] snapCounts = new long[0];
        public long frozenTotalCount;
        public int cursor;
        public int nextSeq;
        public long anchorRevision;
        public long lastSentRevision;
        public int totalEntries;
        /** Final aggregated count per type since the sent state; {@code 0} is a deletion marker. */
        public final DeltaQueue pending = new DeltaQueue();
        public boolean closed;

        Subscription(int id, UUID playerId, UUID channelId) {
            this.id = id;
            this.playerId = playerId;
            this.channelId = channelId;
        }
    }

    /**
     * Allocates the next positive subscription id. When the positive id space is exhausted the
     * counter wraps to 1 and every subscription other than {@code keep} is dropped first, so a
     * reused id can never be confused with a live stream.
     */
    private int allocateSubscriptionId(Subscription keep) {
        if (this.nextSubscriptionId <= 0) {
            List<Subscription> stale = new ArrayList<>();
            for (Subscription other : this.subscriptions.values()) {
                if (other != keep) {
                    stale.add(other);
                }
            }
            for (Subscription other : stale) {
                other.closed = true;
                this.subscriptions.remove(other.playerId, other);
            }
            this.nextSubscriptionId = 1;
        }
        int id = this.nextSubscriptionId;
        // After Integer.MAX_VALUE the counter becomes 0, marking the exhausted state handled above.
        this.nextSubscriptionId = id == Integer.MAX_VALUE ? 0 : id + 1;
        return id;
    }

    // ------------------------------------------------------------------ commands

    public void subscribe(ServerPlayer player, UUID channelId) {
        SuperbiaStorageData data = this.manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null) {
            this.manager.sendFeedback(player, StorageFeedback.CHANNEL_NOT_FOUND);
            return;
        }
        if (!StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, player.getUUID())) {
            this.manager.sendFeedback(player, StorageFeedback.NO_ACCESS);
            return;
        }
        // Silently replace any previous subscription of this player.
        unsubscribe(player);
        Subscription sub = new Subscription(allocateSubscriptionId(null), player.getUUID(), channelId);
        freezeSnapshot(sub, channel, data);
        this.subscriptions.put(player.getUUID(), sub);
        this.manager.sendTo(player, buildHeader(sub, channel, player));
        if (StorageRules.canManage(channel.owner, player.getUUID())) {
            this.manager.sendTo(player, buildWhitelist(channel, data));
        }
        pumpSnapshot(sub, channel, data, player, SNAPSHOT_BYTES_PER_TICK);
    }

    /** Drops this player's subscription regardless of channel. */
    public void unsubscribe(ServerPlayer player) {
        Subscription removed = this.subscriptions.remove(player.getUUID());
        if (removed != null) {
            removed.closed = true;
        }
    }

    /** Drops this player's subscription only when it belongs to {@code channelId}. */
    public void unsubscribe(ServerPlayer player, UUID channelId) {
        Subscription current = this.subscriptions.get(player.getUUID());
        if (current != null && current.channelId.equals(channelId)) {
            this.subscriptions.remove(player.getUUID());
            current.closed = true;
        }
    }

    public boolean isSubscribed(UUID playerId, UUID channelId) {
        Subscription sub = this.subscriptions.get(playerId);
        return sub != null && sub.channelId.equals(channelId) && !sub.closed;
    }

    public int subscriptionIdOf(UUID playerId) {
        Subscription sub = this.subscriptions.get(playerId);
        return sub == null ? 0 : sub.id;
    }

    // ------------------------------------------------------------------ change notifications

    /**
     * Merges content changes into every subscriber's pending queue. The pending value is always the
     * channel's current final aggregated count for that type (so removals become {@code 0} markers).
     */
    public void onContentChanged(ChannelRecord channel, IntLongMap changedFinalCounts) {
        if (changedFinalCounts == null || changedFinalCounts.isEmpty()) {
            return;
        }
        List<Subscription> targets = new ArrayList<>();
        for (Subscription sub : this.subscriptions.values()) {
            if (!sub.closed && sub.channelId.equals(channel.id)) {
                targets.add(sub);
            }
        }
        for (Subscription sub : targets) {
            if (sub.closed || this.subscriptions.get(sub.playerId) != sub) {
                continue;
            }
            changedFinalCounts.forEach((typeId, ignored) -> sub.pending.put(typeId, channel.ledger.getCount(typeId)));
            if (sub.phase == Subscription.Phase.SYNCING && sub.pending.size() > MAX_PENDING_SYNCING) {
                restartSnapshot(sub, channel);
            }
        }
    }

    /** Marks the given types as removed (pending count {@code 0}) for every subscriber of the channel. */
    public void onContentCleared(ChannelRecord channel, int[] typeIds) {
        if (typeIds == null || typeIds.length == 0) {
            return;
        }
        for (Subscription sub : this.subscriptions.values()) {
            if (!sub.closed && sub.channelId.equals(channel.id)) {
                for (int typeId : typeIds) {
                    sub.pending.put(typeId, 0L);
                }
            }
        }
    }

    public void onMetaChanged(ChannelRecord channel) {
        StorageChannelMetaPayload payload = buildMeta(channel);
        for (Subscription sub : new ArrayList<>(this.subscriptions.values())) {
            if (!sub.closed && sub.channelId.equals(channel.id)) {
                ServerPlayer player = playerOf(sub);
                if (player != null) {
                    this.manager.sendTo(player, payload);
                }
            }
        }
    }

    public void onClosed(UUID channelId, ClosedReason reason) {
        Iterator<Map.Entry<UUID, Subscription>> it = this.subscriptions.entrySet().iterator();
        while (it.hasNext()) {
            Subscription sub = it.next().getValue();
            if (sub.channelId.equals(channelId)) {
                sub.closed = true;
                it.remove();
                ServerPlayer player = playerOf(sub);
                if (player != null) {
                    this.manager.sendTo(player, new StorageClosedPayload(channelId, reason.ordinal()));
                }
            }
        }
    }

    /** Revokes or refreshes subscriptions after access rules changed. */
    public void onAccessRulesChanged(ChannelRecord channel) {
        Iterator<Map.Entry<UUID, Subscription>> it = this.subscriptions.entrySet().iterator();
        while (it.hasNext()) {
            Subscription sub = it.next().getValue();
            if (!sub.channelId.equals(channel.id)) {
                continue;
            }
            if (!StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, sub.playerId)) {
                sub.closed = true;
                it.remove();
                ServerPlayer player = playerOf(sub);
                if (player != null) {
                    this.manager.sendTo(player, new StorageClosedPayload(channel.id, ClosedReason.ACCESS_REVOKED.ordinal()));
                }
            } else {
                ServerPlayer player = playerOf(sub);
                if (player != null) {
                    this.manager.sendTo(player, buildMeta(channel));
                    if (StorageRules.canManage(channel.owner, sub.playerId)) {
                        this.manager.sendTo(player, buildWhitelist(channel, this.manager.data()));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    public void tick() {
        if (this.subscriptions.isEmpty()) {
            return;
        }
        SuperbiaStorageData data = this.manager.data();
        List<Subscription> order = new ArrayList<>(this.subscriptions.values());
        int count = order.size();
        int start = Math.floorMod(this.roundRobinCursor, count);
        int globalRemaining = GLOBAL_BYTES_PER_TICK_SOFT_CAP;
        int nextStart = start;
        for (int step = 0; step < count; step++) {
            int index = (start + step) % count;
            Subscription sub = order.get(index);
            if (sub.closed || this.subscriptions.get(sub.playerId) != sub) {
                continue;
            }
            ServerPlayer player = playerOf(sub);
            if (player == null || player.hasDisconnected()) {
                sub.closed = true;
                this.subscriptions.remove(sub.playerId, sub);
                continue;
            }
            ChannelRecord channel = data.findChannel(sub.channelId);
            if (channel == null) {
                sub.closed = true;
                this.subscriptions.remove(sub.playerId, sub);
                this.manager.sendTo(player, new StorageClosedPayload(sub.channelId, ClosedReason.DELETED.ordinal()));
                continue;
            }
            boolean syncing = sub.phase == Subscription.Phase.SYNCING;
            if (!syncing && sub.pending.isEmpty()) {
                continue;
            }
            if (globalRemaining <= 0) {
                // Out of global budget: this subscriber stays first in line for the next tick.
                break;
            }
            int perSubscriber = syncing ? SNAPSHOT_BYTES_PER_TICK : DELTA_BYTES_PER_TICK;
            int quota = Math.min(perSubscriber, globalRemaining);
            int charged = syncing
                    ? pumpSnapshot(sub, channel, data, player, quota)
                    : flushDeltas(sub, data, player, quota);
            globalRemaining -= charged;
            nextStart = (index + 1) % count;
        }
        this.roundRobinCursor = nextStart;
    }

    public void resetAll() {
        for (Subscription sub : this.subscriptions.values()) {
            sub.closed = true;
        }
        this.subscriptions.clear();
        this.roundRobinCursor = 0;
        if (this.meter != null) {
            this.meter.release();
            this.meter = null;
        }
    }

    // ------------------------------------------------------------------ snapshot / delta internals

    private void freezeSnapshot(Subscription sub, ChannelRecord channel, SuperbiaStorageData data) {
        int[] ids = new int[channel.ledger.typeCount()];
        int[] filled = {0};
        channel.ledger.forEachType((typeId, count) -> {
            if (count > 0L && !data.types.descriptor(typeId).isEmpty() && filled[0] < ids.length) {
                ids[filled[0]++] = typeId;
            }
        });
        int n = filled[0];
        Arrays.sort(ids, 0, n);
        sub.snapIds = Arrays.copyOf(ids, n);
        sub.snapCounts = new long[n];
        long total = 0L;
        for (int i = 0; i < n; i++) {
            long count = channel.ledger.getCount(sub.snapIds[i]);
            sub.snapCounts[i] = count;
            total += count;
        }
        sub.totalEntries = n;
        sub.frozenTotalCount = total;
        sub.anchorRevision = channel.ledger.revision();
        sub.lastSentRevision = sub.anchorRevision;
        sub.cursor = 0;
        sub.nextSeq = 0;
        sub.phase = Subscription.Phase.SYNCING;
        sub.pending.clear();
    }

    private void restartSnapshot(Subscription sub, ChannelRecord channel) {
        SuperbiaStorageData data = this.manager.data();
        sub.id = allocateSubscriptionId(sub);
        freezeSnapshot(sub, channel, data);
        ServerPlayer player = playerOf(sub);
        if (player != null) {
            this.manager.sendTo(player, buildHeader(sub, channel, player));
            if (StorageRules.canManage(channel.owner, player.getUUID())) {
                // A new Header resets the client's cached whitelist, so owners get it again.
                this.manager.sendTo(player, buildWhitelist(channel, data));
            }
            pumpSnapshot(sub, channel, data, player, SNAPSHOT_BYTES_PER_TICK);
        }
    }

    private SyncEntryMeter meter() {
        SyncEntryMeter current = this.meter;
        if (current == null) {
            current = new SyncEntryMeter(this.manager.server().registryAccess());
            this.meter = current;
        }
        return current;
    }

    /**
     * Sends snapshot chunks for {@code sub} until {@code byteBudget} is spent or the snapshot ends.
     * The first chunk is always allowed to make progress even when the granted budget is smaller
     * than one regular chunk. Returns the accounted payload bytes of the chunks sent.
     */
    private int pumpSnapshot(Subscription sub, ChannelRecord channel, SuperbiaStorageData data,
                             ServerPlayer player, int byteBudget) {
        int tickRemaining = byteBudget;
        int charged = 0;
        boolean first = true;
        SyncEntryMeter meter = this.meter();
        while (sub.cursor < sub.totalEntries) {
            if (!first && tickRemaining <= PACKET_HEADER_RESERVE) {
                break;
            }
            int packetLimit = first ? SNAPSHOT_MAX_BYTES_PER_CHUNK
                    : Math.min(SNAPSHOT_MAX_BYTES_PER_CHUNK, tickRemaining);
            List<TypeEntry> entries = new ArrayList<>();
            int used = 0;
            while (entries.size() < SNAPSHOT_MAX_ENTRIES_PER_CHUNK && sub.cursor < sub.totalEntries) {
                int index = sub.cursor;
                int typeId = sub.snapIds[index];
                ItemStack descriptor = data.types.descriptor(typeId);
                if (descriptor.isEmpty()) {
                    sub.cursor++;
                    continue;
                }
                long count = sub.snapCounts[index];
                int entryBytes = meter.measureTypeEntry(typeId, count, descriptor);
                int cost = PACKET_HEADER_RESERVE + used + entryBytes;
                if (cost > packetLimit && !(first && entries.isEmpty())) {
                    break;
                }
                entries.add(new TypeEntry(typeId, count, descriptor));
                used += entryBytes;
                sub.cursor++;
                if (cost > packetLimit) {
                    break; // a single oversized row always travels alone
                }
            }
            if (entries.isEmpty()) {
                break;
            }
            int cost = PACKET_HEADER_RESERVE + used;
            this.manager.sendTo(player, new StorageSnapshotChunkPayload(sub.id, sub.nextSeq++, entries));
            charged += cost;
            tickRemaining -= cost;
            first = false;
            if (tickRemaining <= 0) {
                break;
            }
        }
        if (sub.cursor >= sub.totalEntries) {
            this.manager.sendTo(player, new StorageSnapshotCompletePayload(sub.id, sub.totalEntries, sub.anchorRevision));
            sub.phase = Subscription.Phase.SYNCED;
            sub.lastSentRevision = sub.anchorRevision;
        }
        return charged;
    }

    /**
     * Sends pending deltas for {@code sub} within {@code byteBudget}. Every packet carries its own
     * strictly consecutive revision ({@code base + 1}) in send order. A row leaves {@code pending}
     * only once it is measured and accepted into a batch that is sent. Returns accounted bytes.
     */
    private int flushDeltas(Subscription sub, SuperbiaStorageData data, ServerPlayer player, int byteBudget) {
        int tickRemaining = byteBudget;
        int charged = 0;
        boolean first = true;
        SyncEntryMeter meter = this.meter();
        while (!sub.pending.isEmpty()) {
            if (!first && tickRemaining <= PACKET_HEADER_RESERVE) {
                break;
            }
            int packetLimit = first ? DELTA_MAX_BYTES_PER_PACKET
                    : Math.min(DELTA_MAX_BYTES_PER_PACKET, tickRemaining);
            int[] keys = sub.pending.keys();
            List<DeltaEntry> batch = new ArrayList<>();
            int used = 0;
            for (int key : keys) {
                if (batch.size() >= DELTA_MAX_ENTRIES_PER_PACKET) {
                    break;
                }
                long newCount = sub.pending.get(key);
                ItemStack descriptor = ItemStack.EMPTY;
                if (newCount > 0L) {
                    descriptor = data.types.descriptor(key);
                    if (descriptor.isEmpty()) {
                        // Cannot send a non-empty descriptor for an invalid type: tell the client it is gone.
                        newCount = 0L;
                    }
                }
                int entryBytes = meter.measureDeltaEntry(key, newCount, newCount > 0L ? descriptor : null);
                int cost = PACKET_HEADER_RESERVE + used + entryBytes;
                if (cost > packetLimit && !(first && batch.isEmpty())) {
                    break;
                }
                sub.pending.remove(key);
                used += entryBytes;
                batch.add(new DeltaEntry(key, newCount, newCount > 0L ? descriptor : null));
                if (cost > packetLimit) {
                    break; // a single oversized row always travels alone
                }
            }
            if (batch.isEmpty()) {
                break;
            }
            int cost = PACKET_HEADER_RESERVE + used;
            long base = sub.lastSentRevision;
            long revision = base + 1L;
            this.manager.sendTo(player, new StorageDeltaPayload(sub.id, base, revision, batch));
            sub.lastSentRevision = revision;
            charged += cost;
            tickRemaining -= cost;
            first = false;
            if (tickRemaining <= 0) {
                break;
            }
        }
        return charged;
    }

    private StorageHeaderPayload buildHeader(Subscription sub, ChannelRecord channel, ServerPlayer viewer) {
        boolean canManage = StorageRules.canManage(channel.owner, viewer.getUUID());
        return new StorageHeaderPayload(
                sub.id,
                channel.id,
                channel.name,
                channel.owner,
                this.manager.resolveName(channel.owner),
                channel.isPublic(),
                canManage,
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity(),
                sub.totalEntries,
                sub.frozenTotalCount,
                sub.anchorRevision);
    }

    private StorageChannelMetaPayload buildMeta(ChannelRecord channel) {
        return new StorageChannelMetaPayload(
                channel.id,
                channel.name,
                this.manager.resolveName(channel.owner),
                channel.isPublic(),
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity());
    }

    private StorageWhitelistPayload buildWhitelist(ChannelRecord channel, SuperbiaStorageData data) {
        List<WhitelistEntry> entries = new ArrayList<>(channel.whitelist.size());
        for (UUID member : channel.whitelist) {
            entries.add(new WhitelistEntry(member, data.knownNames.getOrDefault(member, member.toString())));
        }
        return new StorageWhitelistPayload(channel.id, entries);
    }

    private ServerPlayer playerOf(Subscription sub) {
        return this.manager.server().getPlayerList().getPlayer(sub.playerId);
    }
}
