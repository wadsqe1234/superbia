package com.superbia.storage.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Pending delta queue: maps {@code typeId -> final aggregated count} where {@code 0} is a legal value
 * meaning "this type was removed". Unlike {@link IntLongMap}, zero values are preserved as tombstones.
 *
 * <p>Used by the streaming sync service to merge changes that happen during snapshot streaming or
 * between delta flushes. Pure Java; server main thread only.</p>
 */
public final class DeltaQueue {
    private final LinkedHashMap<Integer, Long> pending = new LinkedHashMap<>();

    public int size() {
        return this.pending.size();
    }

    public boolean isEmpty() {
        return this.pending.isEmpty();
    }

    public boolean containsKey(int typeId) {
        return this.pending.containsKey(typeId);
    }

    /** Returns the pending final count, or {@code 0} when absent (use {@link #containsKey} to distinguish). */
    public long get(int typeId) {
        Long value = this.pending.get(typeId);
        return value == null ? 0L : value;
    }

    /**
     * Records the final aggregated count for a type. {@code 0} is a deletion marker (tombstone).
     * Repeated puts for the same type overwrite the previous pending value.
     */
    public void put(int typeId, long finalCount) {
        if (typeId < 0) {
            throw new IllegalArgumentException("typeId must be >= 0: " + typeId);
        }
        if (finalCount < 0L) {
            throw new IllegalArgumentException("finalCount must be >= 0: " + finalCount);
        }
        this.pending.put(typeId, finalCount);
    }

    /** Removes the pending entry (if any) and returns its value, or {@code 0} when absent. */
    public long remove(int typeId) {
        Long old = this.pending.remove(typeId);
        return old == null ? 0L : old;
    }

    public void clear() {
        this.pending.clear();
    }

    /** Snapshot of the pending type ids in insertion order. */
    public int[] keys() {
        int[] out = new int[this.pending.size()];
        int n = 0;
        for (Integer key : this.pending.keySet()) {
            out[n++] = Objects.requireNonNull(key);
        }
        return out;
    }

    /** Visits every pending entry (including tombstones with value {@code 0}). */
    public void forEach(IntLongMap.EntryConsumer consumer) {
        for (Map.Entry<Integer, Long> e : this.pending.entrySet()) {
            consumer.accept(e.getKey(), e.getValue());
        }
    }
}
