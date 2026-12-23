package com.superbia.event;

import net.minecraft.server.level.ServerPlayer;

/** Implemented by player inventory lists through Mixin to identify their owner and kind. */
public interface FixedModeInventoryListOwner {
    void superbia$bindFixedModeOwner(ServerPlayer player, int kind);
}
