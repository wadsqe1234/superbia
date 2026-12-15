package com.superbia.asm;

import com.superbia.combat.RawState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 原版血量/存活语义的静态实现。 */
public final class VanillaSemantics {
    private VanillaSemantics() {}

    public static float getHealth(LivingEntity e) {
        return RawState.health(e);
    }

    public static float getMaxHealth(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
        return a == null ? 0.0F : (float) a.getValue();
    }

    public static boolean isDeadOrDying(LivingEntity e) {
        return getHealth(e) <= 0.0F;
    }

    public static boolean isAlive(LivingEntity e) {
        return !isRemoved(e) && getHealth(e) > 0.0F;
    }

    public static boolean isRemoved(Entity e) {
        return e.getRemovalReason() != null;
    }
}
