package com.superbia.item;

import com.superbia.combat.SpearCombat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Dimensional Rift Spear, built as a component-built target Item (target removed SwordItem and
 * Item.onLeftClickEntity). Both vanilla spear attack paths finish in the item's
 * {@code hurtEnemy} hook: left-click stabbing ({@code PiercingWeapon.attack -> Player.stabAttack})
 * and the right-click charge ({@code KineticWeapon.damageEntities -> stabAttack}) call
 * {@code weaponItem.hurtEnemy(livingTarget, this)}. The primary kill arbitration for those two
 * damage attempts lives in {@code SpearAttackHandler} on {@code LivingIncomingDamageEvent}; this
 * hook is the backup for other player-sourced hurtEnemy paths, mirroring {@link SuperbiaSwordItem}.
 */
public class SuperbiaSpearItem extends Item {
    /**
     * Charge condition window for the Dimensional Rift Spear: matches the vanilla 72000-tick
     * "infinite" use duration that {@code Item.getUseDuration} returns for every KINETIC_WEAPON
     * item, so damage, knockback and dismount conditions stay active for the whole hold and only
     * end when the player releases the use key.
     */
    public static final int CHARGE_DURATION_TICKS = 72000;

    public SuperbiaSpearItem(Properties properties) {
        super(properties);
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof Player player && !target.level().isClientSide()) {
            SpearCombat.strike(player, target);
        }
        super.hurtEnemy(stack, target, attacker);
    }
}
