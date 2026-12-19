package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 傲慢之弓的独立伤害类型：不划入弹射物标签，也不把箭实体当作直接攻击者，
 * 用于绕开常规弹射物免疫与闪避判定（来源坐标仍取箭的位置）。
 */
public final class ModDamageTypes {
    private ModDamageTypes() {}

    public static final ResourceKey<DamageType> BOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bow"));
    public static final ResourceKey<DamageType> CROSSBOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "crossbow"));

    public static DamageSource bow(Level level, Entity shooter, Vec3 position) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(BOW);
        return new DamageSource(holder, null, shooter, position);
    }

    public static boolean isBow(DamageSource source) {
        return source != null && source.is(BOW);
    }

    /** 暗物质强化弩的独立伤害类型（同样不划入弹射物标签、直接实体为 null、来源坐标为箭位置）。 */
    public static DamageSource crossbow(Level level, Entity shooter, Vec3 position) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CROSSBOW);
        return new DamageSource(holder, null, shooter, position);
    }

    public static boolean isCrossbow(DamageSource source) {
        return source != null && source.is(CROSSBOW);
    }
}
