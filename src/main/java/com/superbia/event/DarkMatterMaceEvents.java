package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.item.DarkMatterMaceItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.MaceItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 暗物质强化重锤的配套事件：
 * <ul>
 *   <li>摔落保护：主手持有暗物质强化重锤时，玩家不受任何摔落伤害
 *       （LivingFallEvent 在 LivingEntity.causeFallDamage 中触发；damageMultiplier 置 0 即本次摔落伤害为 0）。</li>
 *   <li>下落攻击范围伤害：记录主目标被 hurt 前的原始伤害值，供重锤 hurtEnemy 给周围 4 格内敌对生物造成同数值伤害。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class DarkMatterMaceEvents {
    private DarkMatterMaceEvents() {
    }

    @SubscribeEvent
    public static void onLivingFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player
                && player.getMainHandItem().getItem() instanceof DarkMatterMaceItem) {
            event.setDamageMultiplier(0.0F);
        }
    }

    /**
     * 记录暗物质强化重锤下落攻击命中主目标前的原始伤害值（护甲减免前、与传给主目标 hurt 的值相同），
     * 供 hurtEnemy 给主目标周围 4 格内的敌对生物造成同数值范围伤害；主目标本身被排除，不会受到两次伤害。
     */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (DarkMatterMaceItem.isApplyingAreaDamage()) {
            return;
        }
        if (event.getSource().getDirectEntity() instanceof Player attacker
                && attacker.getMainHandItem().getItem() instanceof DarkMatterMaceItem
                && MaceItem.canSmashAttack(attacker)
                && event.getEntity() instanceof LivingEntity target) {
            DarkMatterMaceItem.recordSmashHit(attacker, target, event.getAmount());
        }
    }
}
