package com.superbia.combat;

import com.superbia.ModItems;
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

/**
 * **否决权覆盖（veto override）**：让傲慢之剑的击杀不被其它模组的事件取消拦住。
 *
 * <h2>原理</h2>
 * 高级防护装备（无尽甲、神装等）的"绝对免疫"都实现在**可取消事件**里：
 * <pre>
 *   LivingDeathEvent  → setCanceled(true) + setHealth(max)   // 死亡否决
 *   AttackEntityEvent → setCanceled(true)                    // 攻击否决（更早一层）
 * </pre>
 * NeoForge 的事件总线会把**已被取消的事件继续派发**给声明了 {@code receiveCanceled = true} 的监听器，
 * 而 {@code LivingEntity.die()} 最终只看事件对象的**最终**取消状态。
 * 所以只要在**最低优先级**把"由我方发起的死亡"重新设为未取消，并再次把血量写 0，
 * 死亡流程就会正常跑完（掉落、死亡消息、成就都不受影响）。
 *
 * <h2>为什么不算针对性代码</h2>
 * 全程不读取对方的物品、物品 id、类名或模组名；判断依据只有一条——
 * **这次死亡/这次攻击是不是由我们的剑发起**。任何模组用事件取消做的"I 免死"都会被同一条规则覆盖。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class VetoOverride {
    private VetoOverride() {}

    /** 正在被我方强制击杀的实体（仅服务端线程使用）。 */
    private static final Set<Entity> PENDING =
            Collections.newSetFromMap(new IdentityHashMap<>());

    public static void markKill(Entity target) {
        PENDING.add(target);
    }

    public static void unmarkKill(Entity target) {
        PENDING.remove(target);
    }

    /**
     * **先手（HIGHEST）**：手持傲慢之剑的攻击在事件链最前面就完成击杀。
     *
     * <p>为什么必须放在 HIGHEST：{@code Player#attack} 的第一步是
     * {@code CommonHooks.onPlayerAttackTarget}，它内部先 post {@code AttackEntityEvent}，
     * 一旦被取消就 {@code return}，后面的 {@code onLeftClickEntity} 与 {@code hurt}
     * 根本不会执行。所以在最高优先级先把目标杀掉，之后无论谁再取消事件都无所谓。</p>
     *
     * <p>目标若穿齐傲慢盔甲，则改为「固定伤害 + 缺口台账」（不秒杀），
     * 由 {@link com.superbia.event.SuperbiaSetGuard} 负责。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttackHighest(AttackEntityEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (!event.getEntity().getMainHandItem().is(ModItems.SUPERBIA_SWORD.get())) {
            return;
        }
        Entity target = event.getTarget();
        if (target.isRemoved()) {
            return;
        }
        if (target instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying()) {
            return;
        }
        if (target instanceof net.minecraft.world.entity.player.Player p
                && com.superbia.event.SuperbiaSetGuard.isFullSet(p)) {
            com.superbia.event.SuperbiaSetGuard.applySwordHit(event.getEntity(), p);
            event.setCanceled(true);
            return;
        }
        ForceKill.kill(target, target.damageSources().genericKill());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            com.superbia.research.ResearchManager.notifyKill(serverPlayer, target);
        }
        event.setCanceled(true);
    }

    /**
     * 最低优先级 + 接收已取消事件：把"我方发起的死亡"的否决权收回。
     * 同时把血量重新写 0 —— 对方在取消死亡时通常会把血量补满。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        Entity entity = event.getEntity();
        if (!PENDING.contains(entity)) {
            return;
        }
        if (!event.isCanceled()) {
            return;                     // 没人投否决票，什么都不用做
        }
        event.setCanceled(false);
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            living.setHealth(0.0F);
        }
    }

    /**
     * 最低优先级 + 接收已取消事件：攻击者手持傲慢之剑时，撤回对攻击的事件否决
     * （某些装备会在 {@code AttackEntityEvent} 阶段就取消攻击，那比我们的命中钩子更早）。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttack(AttackEntityEvent event) {
        if (!event.isCanceled()) {
            return;
        }
        if (!event.getEntity().getMainHandItem().is(ModItems.SUPERBIA_SWORD.get())) {
            return;
        }
        Entity target = event.getTarget();
        if (target.isRemoved()
                || (target instanceof net.minecraft.world.entity.LivingEntity le && le.isDeadOrDying())) {
            return;                     // 先手已经解决，不必再放开攻击链
        }
        event.setCanceled(false);
    }
}
