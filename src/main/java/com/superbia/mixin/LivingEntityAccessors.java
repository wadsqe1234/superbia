package com.superbia.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** LivingEntity 的字段访问器与 tickDeath 调用入口。 */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessors {
    @Accessor("DATA_HEALTH_ID")
    static EntityDataAccessor<Float> superbia$healthId() {
        throw new AssertionError();
    }

    @Invoker("tickDeath")
    void superbia$tickDeath();
}
