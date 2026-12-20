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
 * 本模组的独立伤害类型：弓、弩与傲慢之剑的专属死亡信息。
 */
public final class ModDamageTypes {
    private ModDamageTypes() {}

    public static final ResourceKey<DamageType> BOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bow"));
    public static final ResourceKey<DamageType> CROSSBOW = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "crossbow"));
    public static final ResourceKey<DamageType> SUPERBIA_SWORD = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "superbia_sword"));
    public static final ResourceKey<DamageType> ANNIHILATION = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "annihilation"));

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

    /** 傲慢之剑的专属伤害来源，击杀归功于持剑者。 */
    public static DamageSource superbiaSword(Level level, Entity attacker) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(SUPERBIA_SWORD);
        return new SwordDamageSource(holder, attacker);
    }

    public static boolean isSuperbiaSword(DamageSource source) {
        return source != null && source.is(SUPERBIA_SWORD);
    }

    /** 湮灭弹的范围伤害：独立类型，无直接/间接攻击实体；分段连发依靠 bypasses_cooldown 标签。 */
    public static DamageSource annihilation(Level level) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(ANNIHILATION);
        return new DamageSource(holder);
    }

    public static boolean isAnnihilation(DamageSource source) {
        return source != null && source.is(ANNIHILATION);
    }
}
