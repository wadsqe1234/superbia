package com.superbia.storage.core;

import java.util.Arrays;

/**
 * Compact open-addressing {@code int -> long} map for non-negative type ids and strictly positive values.
 *
 * <p>{@code 0} is never a stored value (it means "absent"). Keys must be {@code >= 0};
 * {@code -1} marks an empty slot and {@code -2} a tombstone. Load factor is kept at or below 0.5.
 * Not thread-safe: storage code only touches it on the server main thread (or a single test thread).</p>
 */
public final class IntLongMap {
    private static final int EMPTY = -1;
    private static final int TOMBSTONE = -2;
    private static final int MIN_CAPACITY = 16;

    private int[] keys;
    private long[] values;
    private int mask;
    private int size;
    /** Occupied slots plus tombstones. */
    private int used;

    public IntLongMap() {
        allocate(MIN_CAPACITY);
    }

    private void allocate(int capacity) {
        this.keys = new int[capacity];
        this.values = new long[capacity];
        Arrays.fill(this.keys, EMPTY);
        this.mask = capacity - 1;
        this.size = 0;
        this.used = 0;
    }

    private static int hash(int key) {
        int h = key * 0x9E3779B9;
        return h ^ (h >>> 16);
    }

    public int size() {
        return this.size;
    }

    public boolean isEmpty() {
        return this.size == 0;
    }

    public boolean containsKey(int key) {
        return findIndex(key) >= 0;
    }

    /** Returns the stored value, or {@code 0} when the key is absent. */
    public long get(int key) {
        int idx = findIndex(key);
        return idx < 0 ? 0L : this.values[idx];
    }

    /**
     * Stores a strictly positive value.
     *
     * @return the previous value, or {@code 0} when the key was absent
     * @throws IllegalArgumentException when {@code key < 0} or {@code value <= 0}
     */
    public long put(int key, long value) {
        if (key < 0) {
            throw new IllegalArgumentException("key must be >= 0: " + key);
        }
        if (value <= 0L) {
            throw new IllegalArgumentException("value must be > 0: " + value);
        }
        int idx = findIndex(key);
        if (idx >= 0) {
            long old = this.values[idx];
            this.values[idx] = value;
            return old;
        }
        if ((this.used + 1) * 2 > this.keys.length) {
            int newCapacity = this.keys.length;
            while ((this.size + 1) * 2 > newCapacity) {
                newCapacity <<= 1;
            }
            rehash(newCapacity);
        }
        idx = hash(key) & this.mask;
        while (this.keys[idx] != EMPTY) {
            idx = (idx + 1) & this.mask;
        }
        this.keys[idx] = key;
        this.values[idx] = value;
        this.size++;
        this.used++;
        return 0L;
    }

    /** Removes the key and returns its old value, or {@code 0} when it was absent. */
    public long remove(int key) {
        int idx = findIndex(key);
        if (idx < 0) {
            return 0L;
        }
        long old = this.values[idx];
        this.keys[idx] = TOMBSTONE;
        this.values[idx] = 0L;
        this.size--;
        return old;
    }

    public void clear() {
        Arrays.fill(this.keys, EMPTY);
        Arrays.fill(this.values, 0L);
        this.size = 0;
        this.used = 0;
    }

    /** Snapshot of the present keys (unordered). */
    public int[] keys() {
        int[] out = new int[this.size];
        int n = 0;
        for (int i = 0; i < this.keys.length; i++) {
            if (this.keys[i] >= 0) {
                out[n++] = this.keys[i];
            }
        }
        return out;
    }

    /** Visits every present entry. The map must not be modified during iteration. */
    public void forEach(EntryConsumer consumer) {
        for (int i = 0; i < this.keys.length; i++) {
            int k = this.keys[i];
            if (k >= 0) {
                consumer.accept(k, this.values[i]);
            }
        }
    }

    private int findIndex(int key) {
        if (key < 0) {
            return -1;
        }
        int idx = hash(key) & this.mask;
        while (true) {
            int k = this.keys[idx];
            if (k == EMPTY) {
                return -1;
            }
            if (k == key) {
                return idx;
            }
            idx = (idx + 1) & this.mask;
        }
    }

    private void rehash(int newCapacity) {
        int[] oldKeys = this.keys;
        long[] oldValues = this.values;
        allocate(newCapacity);
        for (int i = 0; i < oldKeys.length; i++) {
            int k = oldKeys[i];
            if (k >= 0) {
                insertRaw(k, oldValues[i]);
            }
        }
    }

    private void insertRaw(int key, long value) {
        int idx = hash(key) & this.mask;
        while (this.keys[idx] != EMPTY) {
            idx = (idx + 1) & this.mask;
        }
        this.keys[idx] = key;
        this.values[idx] = value;
        this.size++;
        this.used++;
    }

    @FunctionalInterface
    public interface EntryConsumer {
        void accept(int key, long value);
    }
}
