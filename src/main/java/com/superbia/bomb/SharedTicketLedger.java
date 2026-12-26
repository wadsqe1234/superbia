package com.superbia.bomb;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Pure reference-count ledger for shared server chunk tickets. Target 26 TicketStorage deduplicates
 * by type+level and has no owner key, so multiple explosions must only add the physical ticket for
 * the first holder and remove it when the last holder releases it.
 */
public final class SharedTicketLedger<K> {
    private final Map<K, Integer> counts = new LinkedHashMap<>();

    /** Register one holder. Returns true exactly when the caller must add the physical ticket. */
    public synchronized boolean acquire(K key) {
        Objects.requireNonNull(key, "key");
        Integer previous = counts.get(key);
        if (previous == null) {
            counts.put(key, 1);
            return true;
        }
        counts.put(key, previous + 1);
        return false;
    }

    /** Release one holder. Returns true exactly when the caller must remove the physical ticket. */
    public synchronized boolean release(K key) {
        Integer previous = counts.get(key);
        if (previous == null) {
            return false;
        }
        if (previous <= 1) {
            counts.remove(key);
            return true;
        }
        counts.put(key, previous - 1);
        return false;
    }

    public synchronized int count(K key) {
        return counts.getOrDefault(key, 0);
    }

    public synchronized int distinctKeys() {
        return counts.size();
    }
}
