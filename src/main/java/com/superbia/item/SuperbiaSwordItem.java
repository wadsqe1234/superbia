package com.superbia.item;

import com.superbia.combat.ForceKill;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;

/**
 * 傲慢之剑。
 *
 * <p><b>只有玩家手持时才发挥"必杀"能力</b>；其它生物（僵尸、骷髅、铁傀儡、驯服的狼等）
 * 拾取并使用时只享受剑本身的 8 点攻击力，不会触发 {@link ForceKill}。
 * 这既是平衡需要，也避免怪物拿着剑把玩家秒掉。</p>
 *
 * <h2>附魔规则</h2>
 * <ul>
 *   <li><b>不能</b>在附魔台上附魔：{@link #isEnchantable} 返回 false（附魔台取选项时会检查它）；</li>
 *   <li><b>可以</b>用铁砧 + 附魔书附魔：{@link #isBookEnchantable} 显式返回 true，
 *       铁砧路径走的是 {@code canStoreEnchantments} 与这个方法，不经过 {@code isEnchantable}；</li>
 *   <li>附魔后<b>不显示光效</b>：{@link #isFoil} 恒为 false（原版默认实现是 {@code stack.isEnchanted()}）。</li>
 * </ul>
 */
public class SuperbiaSwordItem extends SwordItem {
    public SuperbiaSwordItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    // ------------------------------------------------------------------ 附魔规则

    /** 禁止附魔台附魔（附魔台在计算选项时读取这个）。 */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    /** 允许铁砧 + 附魔书（坑位来自 NeoForge 的 IItemExtension，默认值即 true，这里显式写出以表明意图）。 */
    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    /** 附魔后不显示附魔光效。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    /** 必杀不计入普通伤害事件，这里手动补记一次研发击杀进度。 */
    private static void notifyKill(net.minecraft.world.entity.LivingEntity killer,
                                   net.minecraft.world.entity.Entity target) {
        if (killer instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            com.superbia.research.ResearchManager.notifyKill(serverPlayer, target);
        }
    }

    // ------------------------------------------------------------------ 战斗

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // 关键：只有玩家作为攻击者时才走必杀逻辑
        if (attacker instanceof Player && !target.level().isClientSide()) {
            if (target instanceof Player victim
                    && com.superbia.event.SuperbiaSetGuard.isFullSet(victim)) {
                com.superbia.event.SuperbiaSetGuard.applySwordHit((Player) attacker, victim);
                return super.hurtEnemy(stack, target, attacker);
            }
            ForceKill.kill(target, target.damageSources().genericKill());
            notifyKill(attacker, target);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        // 玩家左键：必杀（早于盾牌/护甲/无敌帧结算）
        if (!entity.level().isClientSide()) {
            if (entity instanceof Player victim
                    && com.superbia.event.SuperbiaSetGuard.isFullSet(victim)) {
                com.superbia.event.SuperbiaSetGuard.applySwordHit(player, victim);
                return super.onLeftClickEntity(stack, player, entity);
            }
            ForceKill.kill(entity, entity.damageSources().genericKill());
            notifyKill(player, entity);
        }
        return super.onLeftClickEntity(stack, player, entity);
    }
}
