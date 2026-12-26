package com.superbia.api.storage;

import net.minecraft.world.item.ItemStack;

/** One stored item type and its channel-wide amount. The descriptor is always a count-1 copy. */
public record StorageStoredType(ItemStack descriptor, long count) {
    public StorageStoredType {
        descriptor = descriptor == null ? ItemStack.EMPTY : descriptor.copyWithCount(1);
        count = Math.max(0L, count);
    }

    /** Returns a defensive copy so callers cannot mutate the stored snapshot. */
    @Override
    public ItemStack descriptor() {
        return this.descriptor.copy();
    }
}
