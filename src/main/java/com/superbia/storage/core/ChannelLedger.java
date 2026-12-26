package com.superbia.storage.core;

import java.util.List;

/**
 * Aggregated content ledger of one channel: up to {@link #SLOTS} mounted {@link DriveLedger}s and the
 * per-type totals derived from them. Holds no name/owner/whitelist/binding (that is the world-level
 * channel record). Single-threaded (server main thread or a test thread).
 *
 * <p>{@code home} stores {@code slot + 1} (because {@link IntLongMap} cannot hold zero): the slot a type
 * is preferentially written to and read from. Invariant: {@code totals[t] == sum(drives[d].get(t))} and
 * {@code totalCount == sum(totals)}.</p>
 */
public final class ChannelLedger {
    public static final int SLOTS = StorageLimits.MAX_DRIVES;

    private final DriveLedger[] drives = new DriveLedger[SLOTS];
    private final IntLongMap totals = new IntLongMap();
    /** typeId -> slot + 1. */
    private final IntLongMap home = new IntLongMap();
    private long totalCount;
    private long revision;
    /** Runtime-only counter bumped when a type becomes present or drives are mounted/unmounted. */
    private long typeGeneration;

    public ChannelLedger(long initialRevision) {
        this.revision = Math.max(0L, initialRevision);
    }

    public long revision() {
        return this.revision;
    }

    /** Changes on new-type inserts and drive mount/unmount, but not on ordinary count edits. */
    public long typeGeneration() {
        return this.typeGeneration;
    }

    /** Used only when rebuilding a ledger from saved data so the persisted revision stays exact. */
    public void restoreRevision(long revision) {
        this.revision = Math.max(0L, revision);
    }

    public int driveCount() {
        int n = 0;
        for (DriveLedger d : this.drives) {
            if (d != null) {
                n++;
            }
        }
        return n;
    }

    public int typeCapacity() {
        return driveCount() * StorageLimits.TYPES_PER_DRIVE;
    }

    public int typeCount() {
        return this.totals.size();
    }

    public long totalCount() {
        return this.totalCount;
    }

    public long getCount(int typeId) {
        return this.totals.get(typeId);
    }

    /** Visits every known type and its aggregated count (unordered). The ledger must not be modified during iteration. */
    public void forEachType(IntLongMap.EntryConsumer consumer) {
        this.totals.forEach(consumer);
    }

    /** Returns the drive in {@code slot} (0..9), or {@code null} when empty/out of range. */
    public DriveLedger driveAt(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        return this.drives[slot];
    }

    /** Returns the slot currently preferred for a type, or {@code -1} when the type is unknown. */
    public int homeSlotOf(int typeId) {
        long h = this.home.get(typeId);
        if (h <= 0L) {
            return -1;
        }
        int slot = (int) (h - 1L);
        return slot >= 0 && slot < SLOTS ? slot : -1;
    }

    public boolean isTypeKnown(int typeId) {
        return this.totals.get(typeId) > 0L;
    }

    public boolean hasFreeTypeSlotOnSomeDrive() {
        return firstDriveWithFreeTypeSlot() >= 0;
    }

    /** Lowest slot whose installed drive still has a free type slot, or {@code -1}. */
    public int firstDriveWithFreeTypeSlot() {
        for (int s = 0; s < SLOTS; s++) {
            DriveLedger d = this.drives[s];
            if (d != null && d.typeCount() < StorageLimits.TYPES_PER_DRIVE) {
                return s;
            }
        }
        return -1;
    }

    /**
     * Inserts items. Existing types always go to their home drive (growing without limit up to
     * {@link Long#MAX_VALUE}); new types go to the first drive with a free type slot.
     *
     * @param simulate when true nothing is modified and the would-be accepted amount is returned
     * @return amount actually accepted (or that would be accepted when simulating)
     */
    public long insert(int typeId, long amount, boolean simulate) {
        if (typeId < 0 || amount <= 0L) {
            return 0L;
        }
        long old = this.totals.get(typeId);
        if (old > 0L) {
            int slot = homeSlotOf(typeId);
            if (slot < 0 || this.drives[slot] == null) {
                return 0L;
            }
            long accepted = Math.min(amount, Long.MAX_VALUE - this.totalCount);
            if (accepted <= 0L) {
                return 0L;
            }
            if (simulate) {
                return accepted;
            }
            long added = this.drives[slot].add(typeId, accepted);
            if (added <= 0L) {
                return 0L;
            }
            this.totals.put(typeId, old + added);
            this.totalCount += added;
            this.revision++;
            return added;
        }
        if (this.totals.size() >= typeCapacity()) {
            return 0L;
        }
        int slot = firstDriveWithFreeTypeSlot();
        if (slot < 0) {
            return 0L;
        }
        long accepted = Math.min(amount, Long.MAX_VALUE - this.totalCount);
        if (accepted <= 0L) {
            return 0L;
        }
        if (simulate) {
            return accepted;
        }
        long added = this.drives[slot].add(typeId, accepted);
        if (added <= 0L) {
            return 0L;
        }
        this.totals.put(typeId, added);
        this.home.put(typeId, slot + 1L);
        this.totalCount += added;
        this.revision++;
        this.typeGeneration++;
        return added;
    }

    /**
     * Extracts items: home drive first, then the remaining slots in ascending order.
     *
     * @param simulate when true nothing is modified and the would-be removed amount is returned
     * @return amount actually removed (or that would be removed when simulating)
     */
    public long extract(int typeId, long amount, boolean simulate) {
        if (typeId < 0 || amount <= 0L) {
            return 0L;
        }
        long have = this.totals.get(typeId);
        if (have <= 0L) {
            return 0L;
        }
        long need = Math.min(amount, have);
        long taken = 0L;
        int homeSlot = homeSlotOf(typeId);
        for (int idx = 0; idx <= SLOTS && need > 0L; idx++) {
            int s;
            if (idx == 0) {
                if (homeSlot < 0) {
                    continue;
                }
                s = homeSlot;
            } else {
                int k = idx - 1;
                if (homeSlot >= 0 && k >= homeSlot) {
                    k++;
                }
                if (k >= SLOTS) {
                    continue;
                }
                s = k;
            }
            DriveLedger d = this.drives[s];
            if (d == null) {
                continue;
            }
            long avail = d.get(typeId);
            if (avail <= 0L) {
                continue;
            }
            long take = Math.min(need, avail);
            if (simulate) {
                taken += take;
                need -= take;
                continue;
            }
            long removed = d.remove(typeId, take);
            if (removed <= 0L) {
                continue;
            }
            long remaining = this.totals.get(typeId) - removed;
            this.totalCount -= removed;
            taken += removed;
            need -= removed;
            if (remaining <= 0L) {
                this.totals.remove(typeId);
                this.home.remove(typeId);
            } else {
                this.totals.put(typeId, remaining);
                if (d.get(typeId) == 0L && homeSlotOf(typeId) == s) {
                    int next = lowestSlotHolding(typeId, -1);
                    if (next >= 0) {
                        this.home.put(typeId, next + 1L);
                    }
                }
            }
        }
        if (!simulate && taken > 0L) {
            this.revision++;
        }
        return taken;
    }

    /**
     * Mounts a drive into an empty slot. Fails atomically (no change) on invalid slot, occupied slot,
     * duplicate drive UUID, or when the aggregated total would overflow {@code long}.
     */
    public boolean mount(int slot, DriveLedger drive) {
        if (slot < 0 || slot >= SLOTS || drive == null || this.drives[slot] != null) {
            return false;
        }
        for (DriveLedger existing : this.drives) {
            if (existing != null && existing.id().equals(drive.id())) {
                return false;
            }
        }
        if (this.totalCount > Long.MAX_VALUE - drive.totalCount()) {
            return false;
        }
        applyMount(slot, drive);
        this.revision++;
        return true;
    }

    private void applyMount(int slot, DriveLedger drive) {
        // Mounting can introduce types already stored on the drive; invalidate derived caches.
        this.typeGeneration++;
        final int slotIndex = slot;
        drive.forEach((typeId, count) -> {
            long old = this.totals.get(typeId);
            long merged = old + count;
            this.totals.put(typeId, merged);
            if (old == 0L) {
                this.home.put(typeId, slotIndex + 1L);
            }
        });
        this.drives[slot] = drive;
        this.totalCount += drive.totalCount();
    }

    /**
     * Unmounts the drive in a slot. The drive's own counts are left untouched.
     *
     * @return the removed drive, or {@code null} when the slot was empty/out of range
     */
    public DriveLedger unmount(int slot) {
        if (slot < 0 || slot >= SLOTS) {
            return null;
        }
        DriveLedger d = this.drives[slot];
        if (d == null) {
            return null;
        }
        final int slotIndex = slot;
        d.forEach((typeId, count) -> {
            long old = this.totals.get(typeId);
            long remaining = old - count;
            if (remaining <= 0L) {
                this.totals.remove(typeId);
                this.home.remove(typeId);
            } else {
                this.totals.put(typeId, remaining);
                if (homeSlotOf(typeId) == slotIndex) {
                    int next = lowestSlotHolding(typeId, slotIndex);
                    if (next >= 0) {
                        this.home.put(typeId, next + 1L);
                    }
                }
            }
        });
        this.drives[slot] = null;
        this.totalCount -= d.totalCount();
        this.revision++;
        this.typeGeneration++;
        return d;
    }

    /**
     * Validates a whole batch without modifying anything. {@code orderedBySlot.get(i)} is the drive
     * intended for slot {@code i} ({@code null} entries are skipped); the list length must be at most
     * {@link #SLOTS}.
     *
     * @return {@link StorageFeedback#OK} when every drive could be mounted, otherwise the first failure:
     *         {@code INVALID_REQUEST} (null list / too long), {@code DRIVE_OCCUPIED},
     *         {@code DRIVE_DUPLICATE} or {@code CAPACITY_OVERFLOW}.
     */
    public StorageFeedback diagnoseMountAll(List<DriveLedger> orderedBySlot) {
        if (orderedBySlot == null || orderedBySlot.size() > SLOTS) {
            return StorageFeedback.INVALID_REQUEST;
        }
        long runningTotal = this.totalCount;
        for (int i = 0; i < orderedBySlot.size(); i++) {
            DriveLedger d = orderedBySlot.get(i);
            if (d == null) {
                continue;
            }
            if (this.drives[i] != null) {
                return StorageFeedback.DRIVE_OCCUPIED;
            }
            for (DriveLedger existing : this.drives) {
                if (existing != null && existing.id().equals(d.id())) {
                    return StorageFeedback.DRIVE_DUPLICATE;
                }
            }
            for (int j = 0; j < i; j++) {
                DriveLedger earlier = orderedBySlot.get(j);
                if (earlier != null && earlier.id().equals(d.id())) {
                    return StorageFeedback.DRIVE_DUPLICATE;
                }
            }
            if (runningTotal > Long.MAX_VALUE - d.totalCount()) {
                return StorageFeedback.CAPACITY_OVERFLOW;
            }
            runningTotal += d.totalCount();
        }
        return StorageFeedback.OK;
    }

    /** Whole-batch validation (all-or-nothing). See {@link #diagnoseMountAll(List)} for the failure reason. */
    public boolean canMountAll(List<DriveLedger> orderedBySlot) {
        return diagnoseMountAll(orderedBySlot) == StorageFeedback.OK;
    }

    /**
     * Mounts every non-null drive of the batch, or none when validation fails. A valid batch with
     * nothing to mount is a no-op that leaves the revision unchanged; otherwise the revision advances once.
     */
    public boolean mountAll(List<DriveLedger> orderedBySlot) {
        if (!canMountAll(orderedBySlot)) {
            return false;
        }
        int mounted = 0;
        for (int i = 0; i < orderedBySlot.size(); i++) {
            DriveLedger d = orderedBySlot.get(i);
            if (d != null) {
                applyMount(i, d);
                mounted++;
            }
        }
        if (mounted > 0) {
            this.revision++;
        }
        return true;
    }

    private int lowestSlotHolding(int typeId, int excludeSlot) {
        for (int s = 0; s < SLOTS; s++) {
            if (s == excludeSlot) {
                continue;
            }
            DriveLedger d = this.drives[s];
            if (d != null && d.get(typeId) > 0L) {
                return s;
            }
        }
        return -1;
    }
}
