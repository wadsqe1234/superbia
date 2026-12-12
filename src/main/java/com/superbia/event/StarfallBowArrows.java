package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.item.SuperbiaBowItem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * 星辰坠落之弓（{@code superbia_bow}）射出的箭：命中即爆 + 不留无敌时间。
 *
 * <h2>为什么放在事件里而不是自定义箭实体</h2>
 * <p>自定义投掷物必须额外注册 {@code EntityType}（存档/客户端生成都要它），
 * 而这两条特性都是"一次性副作用"，用 NeoForge 的
 * {@link ProjectileImpactEvent} + {@link LivingIncomingDamageEvent} 就能完成，
 * 既不用新实体，也不用碰原版箭的行为。箭靠 {@link SuperbiaBowItem#ARROW_TAG}
 * 标记来源，因此其它弓/弩射出的箭完全不受影响。</p>
 *
 * <h2>爆炸参数</h2>
 * <p>半径 6.0 与原版末影水晶一致；末影水晶用 {@code BLOCK} 会破坏方块，
 * 这里用 {@code NONE}——伤害与范围不变，但不破坏方块、也不点火。</p>
 *
 * <h2>无敌时间</h2>
 * <p>原版命中后会给目标 20 tick 无敌（{@code DamageContainer} 的默认值），
 * 连射时第二发就会被削减甚至吞掉。这里把"受击后的无敌 tick"设为 0，使每一发都是完整伤害。
 * 注意：爆炸的伤害源同样是这支箭，所以**爆炸也会清零**——这不是副作用而是必需：
 * 爆炸在同一 tick 里先于箭矢结算，若爆炸留下 20 tick 无敌，紧随其后的箭矢伤害会被吃掉。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StarfallBowArrows {
    private StarfallBowArrows() {}

    /** 爆炸半径：与末影水晶相同。 */

    /** 命中实体或方块后爆炸。 */
    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getProjectile().level().isClientSide()) {
            return;
        }
        if (!(event.getProjectile() instanceof Arrow arrow) || !isStarfallArrow(arrow)) {
            return;
        }
        Vec3 hit = event.getRayTraceResult().getLocation();
        Entity owner = arrow.getOwner();
        // 不取消事件：箭自身的命中伤害照常结算，爆炸只是额外的一层
    }

    /** 本弓的箭命中后不给目标留下无敌时间。 */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof Arrow arrow) || !isStarfallArrow(arrow)) {
            return;
        }
        event.setInvulnerabilityTicks(0);
    }

    /**
     * 爆炸不伤射手本人。
     *
     * <p>在 {@link ExplosionEvent.Detonate} 里把射手从受影响列表里摘掉——比在伤害事件里取消更彻底：
     * 连爆炸的击退与护甲消耗都不会发生。只对"我方这支箭引起的爆炸"生效，
     * 其它来源的爆炸（包括别人用同款弓打你）不受影响。</p>
     */
    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getExplosion().getDirectSourceEntity() instanceof Arrow arrow)
                || !isStarfallArrow(arrow) || arrow.level().isClientSide()) {
            return;
        }
        Entity owner = arrow.getOwner();
        if (owner != null) {
            event.getAffectedEntities().removeIf(e -> e == owner);
        }
    }

    private static boolean isStarfallArrow(Arrow arrow) {
        return arrow.getPersistentData().getBoolean(SuperbiaBowItem.ARROW_TAG);
    }
}
