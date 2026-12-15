package com.superbia.combat;

import com.superbia.mixin.LivingEntityAccessors;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 实体原始状态读取（同步数据 / 移除原因 / 属性值）。 */
public final class RawState {
    private RawState() {}

    private static final EntityDataAccessor<Float> HEALTH = LivingEntityAccessors.superbia$healthId();

    /** 同步数据中的血量。 */
    public static float health(LivingEntity e) {
        return e.getEntityData().get(HEALTH);
    }

    /** 血量 ≤ 0。 */
    public static boolean deadOrDying(LivingEntity e) {
        return health(e) <= 0.0F;
    }

    /** 未移除且血量 > 0。 */
    public static boolean alive(LivingEntity e) {
        return !removed(e) && health(e) > 0.0F;
    }

    /** 未移除（非生命实体）。 */
    public static boolean alive(Entity e) {
        return e instanceof LivingEntity le ? alive(le) : !removed(e);
    }

    /** 移除原因非空。 */
    public static boolean removed(Entity e) {
        return e.getRemovalReason() != null;
    }

    /** 已移除或血量 ≤ 0。 */
    public static boolean gone(Entity e) {
        return removed(e) || (e instanceof LivingEntity le && deadOrDying(le));
    }

    /** 属性里的最大生命值。 */
    public static float maxHealth(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
        return a == null ? 0.0F : (float) a.getValue();
    }
}
