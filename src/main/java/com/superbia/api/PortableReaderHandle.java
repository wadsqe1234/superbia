package com.superbia.api;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Handle to one concrete portable reader stack held by a {@link PortableReaderSource}. All
 * methods are called on the server thread with the same player.
 */
public interface PortableReaderHandle {
    /** Current reader stack (a copy is acceptable; never null; empty if the source became empty). */
    ItemStack stack();

    /** True while this handle still refers to a portable reader held by this source for the player. */
    boolean valid(Player player);

    /**
     * Called after the core modified the reader stack's binding components. The source must
     * persist and synchronise {@code updatedStack} into its own container (replacing the slot
     * stack).
     *
     * @return true when the updated stack was stored; false when the source no longer holds it
     */
    boolean commit(Player player, ItemStack updatedStack);
}
