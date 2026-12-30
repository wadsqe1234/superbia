package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 本模组的独立伤害类型：弓、弩与傲慢之剑的专属死亡信息。
 */
public final class ModDamageTypes {
    private ModDamageTypes() {}

    public static final ResourceKey<DamageType> BOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "bow"));
    public static final ResourceKey<DamageType> CROSSBOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "crossbow"));
    public static final ResourceKey<DamageType> SUPERBIA_SWORD = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "superbia_sword"));
    public static final ResourceKey<DamageType> RIFT_SPEAR = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "rift_spear"));
    public static final ResourceKey<DamageType> ANNIHILATION = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Superbia.MODID, "annihilation"));

    public static DamageSource bow(Level level, Entity shooter, Vec3 position) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(BOW);
        return new DamageSource(holder, null, shooter, position);
    }

    public static boolean isBow(DamageSource source) {
        return source != null && source.is(BOW);
    }

    /** 暗物质强化弩的独立伤害类型（同样不划入弹射物标签、直接实体为 null、来源坐标为箭位置）。 */
    public static DamageSource crossbow(Level level, Entity shooter, Vec3 position) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(CROSSBOW);
        return new DamageSource(holder, null, shooter, position);
    }

    public static boolean isCrossbow(DamageSource source) {
        return source != null && source.is(CROSSBOW);
    }

    /** 傲慢之剑的专属伤害来源，击杀归功于持剑者。 */
    public static DamageSource superbiaSword(Level level, Entity attacker) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(SUPERBIA_SWORD);
        return new SwordDamageSource(holder, attacker);
    }

    /** 维度裂隙之矛的额外抹除伤害：由 hurtEnemy 直接调用，护甲/盾牌/无敌帧均被伤害类型标签穿透。 */
    public static DamageSource riftSpear(Level level, Entity attacker) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(RIFT_SPEAR);
        return new DamageSource(holder, attacker);
    }

    /** 湮灭弹的范围伤害：独立类型，无直接/间接攻击实体；分段连发依靠 bypasses_cooldown 标签。 */
    public static DamageSource annihilation(Level level) {
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(ANNIHILATION);
        return new DamageSource(holder);
    }

    public static boolean isAnnihilation(DamageSource source) {
        return source != null && source.is(ANNIHILATION);
    }
}
