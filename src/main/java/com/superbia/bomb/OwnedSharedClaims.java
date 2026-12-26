package com.superbia.bomb;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure-JDK owner-to-claim bookkeeping over a reference-counted shared resource.
 * Callers translate physicalAdd -> add server ticket and physicalRemove -> remove server ticket.
 */
public final class OwnedSharedClaims<O, K> {
    private final SharedTicketLedger<K> shared = new SharedTicketLedger<>();
    private final Map<O, Set<K>> owned = new LinkedHashMap<>();

    public record Acquired(boolean registered, boolean physicalAdd) {}

    public record Released(boolean released, boolean physicalRemove) {}

    public record OwnerRelease<K>(int releasedCount, List<K> physicalRemovals) {}

    /** Registers key for owner. Duplicate owner/key is idempotent and never adds a reference. */
    public synchronized Acquired acquire(O owner, K key) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(key, "key");
        Set<K> keys = owned.computeIfAbsent(owner, ignored -> new LinkedHashSet<>());
        if (!keys.add(key)) {
            return new Acquired(false, false);
        }
        return new Acquired(true, shared.acquire(key));
    }

    /** Releases only this owner's claim; physical removal is requested only for the last holder. */
    public synchronized Released release(O owner, K key) {
        Set<K> keys = owned.get(owner);
        if (keys == null || !keys.remove(key)) {
            return new Released(false, false);
        }
        if (keys.isEmpty()) {
            owned.remove(owner);
        }
        return new Released(true, shared.release(key));
    }

    /** Releases every remaining claim of one owner and reports exactly which physical resources become free. */
    public synchronized OwnerRelease<K> releaseOwner(O owner) {
        Set<K> keys = owned.remove(owner);
        if (keys == null || keys.isEmpty()) {
            return new OwnerRelease<>(0, List.of());
        }
        List<K> removals = new ArrayList<>();
        int released = 0;
        for (K key : keys) {
            released++;
            if (shared.release(key)) {
                removals.add(key);
            }
        }
        return new OwnerRelease<>(released, List.copyOf(removals));
    }

    public synchronized int refCount(K key) {
        return shared.count(key);
    }

    public synchronized boolean owns(O owner, K key) {
        Set<K> keys = owned.get(owner);
        return keys != null && keys.contains(key);
    }

    public synchronized int ownedKeyCount(O owner) {
        Set<K> keys = owned.get(owner);
        return keys == null ? 0 : keys.size();
    }

    public synchronized int activeOwners() {
        return owned.size();
    }

    public synchronized int distinctResources() {
        return shared.distinctKeys();
    }
}
