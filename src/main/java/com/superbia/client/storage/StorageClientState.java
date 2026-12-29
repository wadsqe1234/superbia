package com.superbia.client.storage;

import com.superbia.api.storage.StorageSearchApi;
import com.superbia.api.storage.StorageSearchEntry;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.TypeEntry;
import com.superbia.storage.net.WhitelistEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Client-side (main thread only) data model behind the storage terminal screen.
 *
 * <p>Holds the accessible channel list, the currently subscribed channel's sync phase, the received
 * rows and the cached, filtered + sorted view. Any subscription-id, sequence or revision mismatch
 * puts the state into "resync needed" ({@link #markResync()}); the screen / client bridge then sends
 * a fresh subscribe request.</p>
 */
public final class StorageClientState {
    public enum SyncPhase { IDLE, WAITING_HEADER, SYNCING, SYNCED, DEAD }

    public enum SortMode {
        NAME_ASC, NAME_DESC, COUNT_DESC, COUNT_ASC, MOD_ASC, MOD_DESC;

        public String langKey() {
            return "gui.superbia.storage.sort." + name().toLowerCase(Locale.ROOT);
        }
    }

    /** One visible storage row; search key, display name and formatted count are cached on creation/update. */
    public static final class Row {
        public final int typeId;
        public long count;
        public ItemStack descriptor;
        public final String searchKey;
        /** Namespace (mod id) of the item, used by the mod-name sort modes. */
        public final String modId;
        /** Immutable view handed to optional search providers. */
        public final StorageSearchEntry searchEntry;
        public final Component name;
        /** Resolved plain display name, cached once for search and name-based sorting. */
        public final String plainName;
        public String formattedCount;

        public Row(int typeId, long count, ItemStack descriptor) {
            this.typeId = typeId;
            this.descriptor = descriptor.copyWithCount(1);
            this.count = count;
            this.name = this.descriptor.getHoverName();
            this.plainName = this.name.getString();
            String itemKey = BuiltInRegistries.ITEM.getKey(this.descriptor.getItem()).toString();
            this.modId = BuiltInRegistries.ITEM.getKey(this.descriptor.getItem()).getNamespace();
            this.searchKey = (this.plainName + " " + itemKey).toLowerCase(Locale.ROOT);
            this.searchEntry = new StorageSearchEntry(itemKey, this.plainName, this.modId);
            this.formattedCount = formatCount(count);
        }
    }

    public final List<ChannelSummary> channels = new ArrayList<>();
    public int lastRequestId = 0;
    /** Incremented whenever a channel-list response matching {@link #lastRequestId} is applied. */
    public int channelListRevision = 0;

    public UUID currentChannelId;
    public int subscriptionId = -1;
    public SyncPhase phase = SyncPhase.IDLE;
    public long localRevision;
    public int expectedChunkSeq;
    public int totalEntries;
    public int receivedEntries;
    public final LinkedHashMap<Integer, Row> rows = new LinkedHashMap<>();

    public String filter = "";
    public SortMode sortMode = SortMode.NAME_ASC;
    private final List<Row> view = new ArrayList<>();
    private boolean viewDirty;
    /** Cached sum of all row counts; invalidated only when rows are reset/chunked/delta-updated. */
    private long cachedTotalCount;
    private boolean totalCountDirty = true;

    public StorageHeaderPayload header;
    public final List<WhitelistEntry> whitelist = new ArrayList<>();

    /** Reader mode: true while the open menu comes from a bound portable or wall reader. */
    public boolean boundMode;
    public UUID boundChannelId;
    public String boundChannelName;

    /** Management-from-list context: independent of the subscribed channel view. */
    public UUID listManageChannelId;
    public StorageHeaderPayload listManageHeader;
    public final List<WhitelistEntry> listManageWhitelist = new ArrayList<>();

    public int feedbackCode = -1;
    public long feedbackUntilMillis = 0L;

    public static String formatCount(long count) {
        return String.format(Locale.ROOT, "%,d", count);
    }

    /** Counts below this value are shown in full inside the grid cells. */
    public static final long COMPACT_FROM = 100_000L;

    /**
     * Compact display for grid cells: exact with grouping below {@link #COMPACT_FROM}, otherwise a
     * short SI-style value such as {@code 123K}, {@code 1.23M} or {@code 9.22E}. The exact grouped
     * number is shown in the hover tooltip.
     */
    public static String formatCompact(long count) {
        if (count < COMPACT_FROM) {
            return formatCount(count);
        }
        String[] units = {"K", "M", "B", "T", "Q", "E"};
        double value = (double) count;
        int unit = -1;
        while (value >= 1000.0 && unit < units.length - 1) {
            value /= 1000.0;
            unit++;
        }
        String number;
        if (value >= 100.0) {
            long rounded = Math.round(value);
            if (rounded >= 1000L && unit < units.length - 1) {
                // Rounding crossed into the next unit (999.6K -> 1M).
                unit++;
                value /= 1000.0;
                number = trimZeros(String.format(Locale.ROOT, "%.2f", value));
            } else {
                number = Long.toString(rounded);
            }
        } else if (value >= 10.0) {
            number = trimZeros(String.format(Locale.ROOT, "%.1f", value));
        } else {
            number = trimZeros(String.format(Locale.ROOT, "%.2f", value));
        }
        return number + units[unit];
    }

    private static String trimZeros(String value) {
        if (value.indexOf('.') < 0) {
            return value;
        }
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && value.charAt(end - 1) == '.') {
            end--;
        }
        return value.substring(0, end);
    }

    /**
     * Short count overlay for a storage slot. Small amounts stay exact ({@code 1..999}); larger
     * amounts use at most four characters ({@code 1.2K}, {@code 12K}, {@code 123K}, {@code 9.2E})
     * so the vanilla-style overlay stays readable inside a single slot. Hovering shows the exact value.
     */
    public static String formatSlotCount(long count) {
        if (count < 1000L) {
            return Long.toString(count);
        }
        String[] units = {"K", "M", "B", "T", "Q", "E"};
        double value = (double) count;
        int unit = -1;
        while (value >= 1000.0 && unit < units.length - 1) {
            value /= 1000.0;
            unit++;
        }
        if (value >= 100.0) {
            long rounded = Math.round(value);
            if (rounded >= 1000L && unit < units.length - 1) {
                unit++;
                value /= 1000.0;
                return trimZeros(String.format(Locale.ROOT, "%.1f", value)) + units[unit];
            }
            return rounded + units[unit];
        }
        if (value >= 10.0) {
            return Math.round(value) + units[unit];
        }
        return trimZeros(String.format(Locale.ROOT, "%.1f", value)) + units[unit];
    }

    // ------------------------------------------------------------------ list / channel reset

    public void onChannelList(StorageChannelListPayload payload) {
        if (payload.requestId() != this.lastRequestId) {
            return;
        }
        this.channels.clear();
        this.channels.addAll(payload.channels());
        this.channelListRevision++;
    }

    public void resetForChannelList() {
        this.currentChannelId = null;
        this.subscriptionId = -1;
        this.phase = SyncPhase.IDLE;
        this.localRevision = 0L;
        this.expectedChunkSeq = 0;
        this.totalEntries = 0;
        this.receivedEntries = 0;
        this.rows.clear();
        this.cachedTotalCount = 0L;
        this.totalCountDirty = false;
        this.view.clear();
        this.viewDirty = false;
        this.header = null;
        this.whitelist.clear();
        this.filter = "";
    }

    /** Starts managing an owned channel straight from the channel list without subscribing to it. */
    public void beginListManage(ChannelSummary summary) {
        this.listManageChannelId = summary.id();
        this.listManageHeader = new StorageHeaderPayload(-1, summary.id(), summary.name(), summary.ownerId(),
                summary.ownerName(), summary.publicAccess(), true, summary.installedDrives(), summary.typeCapacity(),
                summary.typeCount(), summary.totalCount(), 0L);
        this.listManageWhitelist.clear();
    }

    public void endListManage() {
        this.listManageChannelId = null;
        this.listManageHeader = null;
        this.listManageWhitelist.clear();
    }

    public void resetForHeader(StorageHeaderPayload payload) {
        this.currentChannelId = payload.channelId();
        this.subscriptionId = payload.subscriptionId();
        this.phase = SyncPhase.SYNCING;
        this.localRevision = payload.revision();
        this.expectedChunkSeq = 0;
        this.totalEntries = payload.typeCount();
        this.receivedEntries = 0;
        this.rows.clear();
        this.cachedTotalCount = 0L;
        this.totalCountDirty = false;
        this.view.clear();
        this.viewDirty = false;
        this.header = payload;
        this.whitelist.clear();
    }

    // ------------------------------------------------------------------ sync packets

    /** @return {@code true} when the stream broke and the client must resubscribe */
    public boolean onChunk(StorageSnapshotChunkPayload payload) {
        if (payload.subscriptionId() != this.subscriptionId || this.phase != SyncPhase.SYNCING) {
            return false;
        }
        if (payload.sequence() != this.expectedChunkSeq) {
            return markResync();
        }
        for (TypeEntry entry : payload.entries()) {
            if (entry.typeId() < 0 || entry.count() <= 0L || entry.descriptor() == null || entry.descriptor().isEmpty()) {
                return markResync();
            }
            this.rows.put(entry.typeId(), new Row(entry.typeId(), entry.count(), entry.descriptor()));
            this.totalCountDirty = true;
        }
        this.receivedEntries += payload.entries().size();
        this.expectedChunkSeq++;
        if (this.receivedEntries > this.totalEntries) {
            return markResync();
        }
        return false;
    }

    public boolean onComplete(StorageSnapshotCompletePayload payload) {
        if (payload.subscriptionId() != this.subscriptionId || this.phase != SyncPhase.SYNCING) {
            return false;
        }
        if (payload.totalEntries() != this.receivedEntries || this.receivedEntries != this.totalEntries
                || payload.revision() != this.localRevision) {
            return markResync();
        }
        this.phase = SyncPhase.SYNCED;
        rebuildView();
        return false;
    }

    public boolean onDelta(StorageDeltaPayload payload) {
        if (payload.subscriptionId() != this.subscriptionId || this.phase != SyncPhase.SYNCED) {
            return false;
        }
        if (payload.baseRevision() != this.localRevision) {
            return markResync();
        }
        for (DeltaEntry entry : payload.deltas()) {
            if (entry.typeId() < 0 || entry.newCount() < 0L) {
                return markResync();
            }
            if (entry.newCount() == 0L) {
                this.rows.remove(entry.typeId());
                this.totalCountDirty = true;
                continue;
            }
            ItemStack descriptor = entry.descriptor();
            if (descriptor == null || descriptor.isEmpty()) {
                return markResync();
            }
            Row existing = this.rows.get(entry.typeId());
            if (existing != null) {
                existing.count = entry.newCount();
                existing.descriptor = descriptor.copyWithCount(1);
                existing.formattedCount = formatCount(entry.newCount());
            } else {
                this.rows.put(entry.typeId(), new Row(entry.typeId(), entry.newCount(), descriptor));
            }
            this.totalCountDirty = true;
        }
        this.localRevision = payload.revision();
        // Coalesce bursts of delta packets into one rebuild on the next view read.
        this.viewDirty = true;
        return false;
    }

    public void onMeta(StorageChannelMetaPayload payload) {
        if (this.header != null && this.currentChannelId != null && this.currentChannelId.equals(payload.channelId())) {
            StorageHeaderPayload old = this.header;
            this.header = new StorageHeaderPayload(old.subscriptionId(), old.channelId(), payload.name(), old.ownerId(),
                    payload.ownerName(), payload.publicAccess(), old.canManage(), payload.installedDrives(),
                    payload.typeCapacity(), old.typeCount(), old.totalCount(), old.revision());
        }
        if (this.listManageChannelId != null && this.listManageChannelId.equals(payload.channelId())
                && this.listManageHeader != null) {
            StorageHeaderPayload old = this.listManageHeader;
            this.listManageHeader = new StorageHeaderPayload(old.subscriptionId(), old.channelId(), payload.name(),
                    old.ownerId(), payload.ownerName(), payload.publicAccess(), old.canManage(),
                    payload.installedDrives(), payload.typeCapacity(), old.typeCount(), old.totalCount(), old.revision());
        }
        for (int i = 0; i < this.channels.size(); i++) {
            ChannelSummary old = this.channels.get(i);
            if (old.id().equals(payload.channelId())) {
                this.channels.set(i, new ChannelSummary(old.id(), payload.name(), old.ownerId(), payload.ownerName(),
                        payload.publicAccess(), old.canManage(), old.bound(), payload.installedDrives(),
                        payload.typeCapacity(), old.typeCount(), old.totalCount()));
                break;
            }
        }
    }

    /** @return {@code true} when the current channel was closed and the state returned to the channel list */
    public boolean onClosed(StorageClosedPayload payload) {
        if (this.currentChannelId == null || !this.currentChannelId.equals(payload.channelId())) {
            return false;
        }
        resetForChannelList();
        return true;
    }

    public void onWhitelist(StorageWhitelistPayload payload) {
        if (this.currentChannelId != null && this.currentChannelId.equals(payload.channelId())) {
            this.whitelist.clear();
            this.whitelist.addAll(payload.entries());
        }
        if (this.listManageChannelId != null && this.listManageChannelId.equals(payload.channelId())) {
            this.listManageWhitelist.clear();
            this.listManageWhitelist.addAll(payload.entries());
        }
    }

    public void applyFeedback(int code) {
        this.feedbackCode = code;
        this.feedbackUntilMillis = System.currentTimeMillis() + 4000L;
    }

    public boolean hasActiveFeedback() {
        return this.feedbackCode >= 0 && System.currentTimeMillis() < this.feedbackUntilMillis;
    }

    // ------------------------------------------------------------------ filter / sort / view cache

    /** Returns the filtered/sorted row view, rebuilding once if deltas arrived since the last read. */
    public List<Row> view() {
        if (this.viewDirty) {
            rebuildView();
        }
        return this.view;
    }

    public void setFilter(String filter) {
        String normalized = filter == null ? "" : filter;
        if (!normalized.equals(this.filter)) {
            this.filter = normalized;
            rebuildView();
        }
    }

    /** Selects a sort mode directly from the sort menu; no-op when it is already active. */
    public void setSortMode(SortMode mode) {
        if (mode != null && mode != this.sortMode) {
            this.sortMode = mode;
            rebuildView();
        }
    }

    /** True from the moment a header arrived until the snapshot is complete. */
    public boolean isSynced() {
        return this.phase == SyncPhase.SYNCED;
    }

    public long derivedTypeCount() {
        return this.rows.size();
    }

    public long derivedTotalCount() {
        if (this.totalCountDirty) {
            long total = 0L;
            for (Row row : this.rows.values()) {
                total += row.count;
            }
            this.cachedTotalCount = total;
            this.totalCountDirty = false;
        }
        return this.cachedTotalCount;
    }

    public boolean markResync() {
        if (this.phase == SyncPhase.DEAD) {
            return false;
        }
        this.phase = SyncPhase.WAITING_HEADER;
        return true;
    }

    /** Rebuilds the cached filtered + sorted view. Only call when rows, filter or sort mode changed. */
    public void rebuildView() {
        this.view.clear();
        String needle = this.filter.trim().toLowerCase(Locale.ROOT);
        for (Row row : this.rows.values()) {
            if (needle.isEmpty() || row.searchKey.contains(needle)
                    || StorageSearchApi.matchesOptional(row.searchEntry, needle)) {
                this.view.add(row);
            }
        }
        Comparator<Row> byName = (a, b) -> {
            int cmp = String.CASE_INSENSITIVE_ORDER.compare(a.plainName, b.plainName);
            return cmp != 0 ? cmp : Integer.compare(a.typeId, b.typeId);
        };
        Comparator<Row> byMod = (a, b) -> {
            int cmp = String.CASE_INSENSITIVE_ORDER.compare(a.modId, b.modId);
            return cmp != 0 ? cmp : byName.compare(a, b);
        };
        Comparator<Row> comparator = switch (this.sortMode) {
            case NAME_ASC -> byName;
            case NAME_DESC -> byName.reversed();
            case COUNT_DESC -> (a, b) -> {
                int cmp = Long.compare(b.count, a.count);
                return cmp != 0 ? cmp : byName.compare(a, b);
            };
            case COUNT_ASC -> (a, b) -> {
                int cmp = Long.compare(a.count, b.count);
                return cmp != 0 ? cmp : byName.compare(a, b);
            };
            case MOD_ASC -> byMod;
            // Reverse only the mod grouping; items of the same mod remain name-ascending.
            case MOD_DESC -> (a, b) -> {
                int cmp = String.CASE_INSENSITIVE_ORDER.compare(b.modId, a.modId);
                return cmp != 0 ? cmp : byName.compare(a, b);
            };
        };
        this.view.sort(comparator);
        this.viewDirty = false;
    }
}
