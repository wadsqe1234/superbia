package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 我方剑击杀的事件裁决：最高优先级先手结算，最低优先级收回死亡否决。 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class VetoOverride {
    private VetoOverride() {}

    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger("superbia/diag");

    /** 正在被我方强制击杀的实体（仅服务端线程使用）。 */
    private static final Set<Entity> PENDING =
            Collections.newSetFromMap(new IdentityHashMap<>());

    public static void markKill(Entity target) {
        PENDING.add(target);
    }

    public static void unmarkKill(Entity target) {
        PENDING.remove(target);
    }

    /** 该实体是否正在被我方强制击杀（供方法级死亡拦截放行使用）。 */
    public static boolean isPending(Entity entity) {
        return PENDING.contains(entity);
    }

    /** 攻击事件最高优先级：傲慢之剑/维度裂隙之矛击杀，或对穿齐四件套的玩家先结算固定伤害再取消攻击链。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackHighest(AttackEntityEvent event) {
        if (event.isCanceled()) {
            return;
        }
        Entity target = event.getTarget();
        if (RawState.removed(target)) {
            return;
        }
        boolean attackerHasSword = event.getEntity().getMainHandItem().getItem()
                instanceof com.superbia.item.SuperbiaSwordItem;
        boolean attackerHasSpear = event.getEntity().getMainHandItem().getItem()
                instanceof com.superbia.item.SuperbiaSpearItem;
        // 受傲慢盔甲守护的玩家（穿齐四件套或卸甲宽限内、且不在破甲窗口）：取消整条攻击链，不执行命中回调。
        if (target instanceof net.minecraft.world.entity.player.Player guarded
                && com.superbia.event.SuperbiaSetGuard.isGuarded(guarded)) {
            if (attackerHasSword) {
                com.superbia.event.SuperbiaSetGuard.applySwordHit(event.getEntity(), guarded);
            } else if (attackerHasSpear) {
                // 与傲慢之剑同入口：受守护玩家在攻击事件层就结算固定伤害（矛 5 / 剑 10），
                // 否则后续 LOWEST 取消会让左键戳刺走不到 LivingIncomingDamageEvent。
                com.superbia.event.SuperbiaSetGuard.applySpearHit(event.getEntity(), guarded);
            }
            event.setCanceled(true);
            return;
        }
        if (!attackerHasSword) {
            return;
        }
        if (target instanceof net.minecraft.world.entity.LivingEntity le && RawState.deadOrDying(le)) {
            return;
        }
        SwordKills.kill(target, event.getEntity());
        event.setCanceled(true);
    }

    /** 死亡事件最低优先级：收回我方击杀的死亡否决、补写血量，并记录死亡是否提交。 */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (PENDING.contains(entity) && event.isCanceled()) {
            event.setCanceled(false);
            if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                living.setHealth(0.0F);
            }
        }
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            com.superbia.event.SuperbiaSetGuard.recordDeathFate(player, event.isCanceled());
            if (ForceKillState.isTracked(player)) {
                ForceKillState.untrack(player);
                LOG.info("[superbia] forcekill settled by death event (canceled={}) for {}",
                        event.isCanceled(), player.getGameProfile().name());
            }
        }
    }

    /** 攻击事件最低优先级：傲慢之剑的攻击若被取消则不保留（目标穿齐盔甲时保留取消）。 */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttack(AttackEntityEvent event) {
        if (!event.isCanceled()) {
            return;
        }
        if (!(event.getEntity().getMainHandItem().getItem() instanceof com.superbia.item.SuperbiaSwordItem)) {
            return;
        }
        Entity target = event.getTarget();
        if (RawState.removed(target)
                || (target instanceof net.minecraft.world.entity.LivingEntity le && RawState.deadOrDying(le))) {
            return;                     // 先手已经解决，不必再放开攻击链
        }
        if (target instanceof net.minecraft.world.entity.player.Player guarded
                && com.superbia.event.SuperbiaSetGuard.isGuarded(guarded)) {
            return;                     // 自家盔甲的受保护玩家：不接受第二次结算
        }
        event.setCanceled(false);
    }
}
