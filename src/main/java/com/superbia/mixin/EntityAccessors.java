package com.superbia.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Entity 的原版状态操作入口（供守护 Watchdog 清理被直写的 removalReason）。 */
@Mixin(Entity.class)
public interface EntityAccessors {
    @Invoker("unsetRemoved")
    void superbia$unsetRemoved();
}
