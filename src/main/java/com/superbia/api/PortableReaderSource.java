package com.superbia.api;

import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Add-on supplied source of a Portable Black Hole Information Reader held outside the player's
 * main inventory (for example, an equipment slot managed by an add-on). Queried on the server
 * thread with a server player.
 */
@FunctionalInterface
public interface PortableReaderSource {
    /**
     * Returns a handle for a portable reader currently held by this source for the player, or
     * {@link Optional#empty()} when this source holds none.
     */
    Optional<PortableReaderHandle> find(Player player);
}
