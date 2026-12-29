package com.superbia.mixin;

import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;
import java.util.UUID;

/** PersistentEntitySectionManager 的 knownUuids 占用集合入口（守护 Watchdog 清理陈旧 UUID）。 */
@Mixin(PersistentEntitySectionManager.class)
public interface PersistentEntitySectionManagerAccessor {
    @Accessor("knownUuids")
    Set<UUID> superbia$knownUuids();
}
