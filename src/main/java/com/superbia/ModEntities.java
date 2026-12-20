package com.superbia;

import com.superbia.entity.BlackHole;
import com.superbia.entity.DarkMatterArrow;
import com.superbia.entity.EnergyDummy;
import com.superbia.entity.FallingAnnihilationBomb;
import com.superbia.entity.MirrorDummy;
import com.superbia.entity.SuperbiaArrow;
import com.superbia.entity.ThrownBlackhole;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 实体注册。
 *
 * <p>注意：{@link MirrorDummy} / {@link EnergyDummy} 是**仅开发环境**的测试实体，
 * 正式 jar 中不注册（{@link DevFlags#DEBUG_TOOLS} 为 false）。</p>
 *
 * <p>{@link ThrownBlackhole}（投掷物）与 {@link BlackHole}（展开的黑洞）是正式内容，
 * 任何时候都会注册。</p>
 */
public final class ModEntities {
    private ModEntities() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Superbia.MODID);

    /** 测试实体：模拟"自定义血量 + 超高阈值秒杀"的 Boss（正式版为 null）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<MirrorDummy>> MIRROR_DUMMY;

    /** 测试实体：血量通过率，作为 coreEnergy 测试，用以验证"伤害结构匹配"（正式版为 null）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<EnergyDummy>> ENERGY_DUMMY;

    /** 投掷中的微型黑洞（雪球式飞行物）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownBlackhole>> THROWN_BLACKHOLE =
            ENTITIES.register("thrown_blackhole", () -> EntityType.Builder
                    .<ThrownBlackhole>of(ThrownBlackhole::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("thrown_blackhole"));

    /** 傲慢之弓射出的箭（自定义实体，带范围伤害与独立伤害来源）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<SuperbiaArrow>> SUPERBIA_ARROW =
            ENTITIES.register("superbia_arrow", () -> EntityType.Builder
                    .<SuperbiaArrow>of(SuperbiaArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(20)
                    .build("superbia_arrow"));

    /** 暗物质强化弩射出的箭（紫黑配色，独立伤害来源）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<DarkMatterArrow>> DARK_MATTER_ARROW =
            ENTITIES.register("dark_matter_arrow", () -> EntityType.Builder
                    .<DarkMatterArrow>of(DarkMatterArrow::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(4)
                    .updateInterval(20)
                    .build("dark_matter_arrow"));

    /** 展开后的黑洞：纯牵引 + 纯渲染，存在 5 秒。 */
    public static final DeferredHolder<EntityType<?>, EntityType<BlackHole>> BLACK_HOLE =
            ENTITIES.register("black_hole", () -> EntityType.Builder
                    .<BlackHole>of(BlackHole::new, MobCategory.MISC)
                    .sized(1.8F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .fireImmune()
                    .build("black_hole"));

    /** 从天而降的湮灭弹实体（10 秒后落地爆炸）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<FallingAnnihilationBomb>> ANNIHILATION_BOMB =
            ENTITIES.register("annihilation_bomb", () -> EntityType.Builder
                    .<FallingAnnihilationBomb>of(FallingAnnihilationBomb::new, MobCategory.MISC)
                    .sized(4.8F, 5.8F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .fireImmune()
                    .build("annihilation_bomb"));

    static {
        if (DevFlags.DEBUG_TOOLS) {
            MIRROR_DUMMY = ENTITIES.register("mirror_dummy", () -> EntityType.Builder
                    .of(MirrorDummy::new, MobCategory.CREATURE)   // 友好生物：和平模式不消失
                    .sized(0.9F, 1.4F)
                    .build("mirror_dummy"));

            ENERGY_DUMMY = ENTITIES.register("energy_dummy", () -> EntityType.Builder
                    .of(EnergyDummy::new, MobCategory.CREATURE)
                    .sized(0.9F, 1.4F)
                    .build("energy_dummy"));
        } else {
            MIRROR_DUMMY = null;
            ENERGY_DUMMY = null;
        }
    }
}
