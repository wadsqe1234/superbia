package com.superbia.storage.core;

import java.util.Objects;
import java.util.UUID;

/**
 * Content ledger of a single drive: {@code typeId -> count (> 0)} plus the total count.
 *
 * <p>A drive holds at most {@link StorageLimits#TYPES_PER_DRIVE} distinct types and at most
 * {@link Long#MAX_VALUE} items in total. The ledger is independent of channels; it is stored in the
 * world data under the drive UUID and keeps its content when unmounted.</p>
 */
public final class DriveLedger {
    private final UUID id;
    private final IntLongMap counts = new IntLongMap();
    private long totalCount;
    private long revision;

    public DriveLedger(UUID id) {
        this(id, 0L);
    }

    public DriveLedger(UUID id, long initialRevision) {
        this.id = Objects.requireNonNull(id, "id");
        this.revision = Math.max(0L, initialRevision);
    }

    public UUID id() {
        return this.id;
    }

    public long get(int typeId) {
        return this.counts.get(typeId);
    }

    public boolean hasType(int typeId) {
        return this.counts.get(typeId) > 0L;
    }

    public int typeCount() {
        return this.counts.size();
    }

    public long totalCount() {
        return this.totalCount;
    }

    public boolean hasFreeTypeSlot() {
        return typeCount() < StorageLimits.TYPES_PER_DRIVE;
    }

    public int freeTypeSlots() {
        return Math.max(0, StorageLimits.TYPES_PER_DRIVE - typeCount());
    }

    /**
     * Adds items of a type. New types require a free type slot.
     *
     * @return the amount actually accepted ({@code 0} when rejected or saturated)
     */
    public long add(int typeId, long amount) {
        if (typeId < 0 || amount <= 0L) {
            return 0L;
        }
        long current = this.counts.get(typeId);
        if (current <= 0L && typeCount() >= StorageLimits.TYPES_PER_DRIVE) {
            return 0L;
        }
        long room = Long.MAX_VALUE - this.totalCount;
        long accepted = Math.min(amount, room);
        if (accepted <= 0L) {
            return 0L;
        }
        this.counts.put(typeId, current + accepted);
        this.totalCount += accepted;
        this.revision++;
        return accepted;
    }

    /**
     * Removes up to {@code amount} items of a type. A type whose count reaches zero is dropped.
     *
     * @return the amount actually removed
     */
    public long remove(int typeId, long amount) {
        if (typeId < 0 || amount <= 0L) {
            return 0L;
        }
        long have = this.counts.get(typeId);
        if (have <= 0L) {
            return 0L;
        }
        long taken = Math.min(amount, have);
        long remaining = have - taken;
        if (remaining == 0L) {
            this.counts.remove(typeId);
        } else {
            this.counts.put(typeId, remaining);
        }
        this.totalCount -= taken;
        this.revision++;
        return taken;
    }

    public void forEach(IntLongMap.EntryConsumer consumer) {
        this.counts.forEach(consumer);
    }

    /** Monotonic debug/version counter; the storage core does not depend on its exact value. */
    public long revision() {
        return this.revision;
    }
}
