package com.superbia.item;

import com.superbia.combat.SwordKills;
import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Pride sword, rebuilt as a component-built target Item (target removed SwordItem and
 * Item.onLeftClickEntity). Player attacks are arbitrated before vanilla damage by the active
 * VetoOverride AttackEntityEvent handlers; this hook covers other player-sourced hurtEnemy paths.
 */
public class SuperbiaSwordItem extends Item {
    public SuperbiaSwordItem(Properties properties) {
        super(properties);
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof Player player && !target.level().isClientSide()) {
            if (target instanceof Player victim && SuperbiaSetGuard.isGuarded(victim)) {
                SuperbiaSetGuard.applySwordHit(player, victim);
            } else {
                SwordKills.kill(target, player);
            }
        }
        super.hurtEnemy(stack, target, attacker);
    }

    /** Enchanted books may still store enchantments, but the sword itself never glints. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    /**
     * Target enchanting-table eligibility separately requires ENCHANTABLE (removed at registration),
     * while anvil book support calls this NeoForge item hook. Upstream explicitly allowed books.
     */
    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return true;
    }
}
