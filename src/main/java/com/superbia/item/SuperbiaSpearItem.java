package com.superbia.item;

import com.superbia.combat.ModDamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Dimensional Rift Spear, built as a component-built target Item (target removed SwordItem and
 * Item.onLeftClickEntity). Both vanilla spear attack paths finish in the item's
 * {@code hurtEnemy} hook: left-click stabbing ({@code PiercingWeapon.attack -> Player.stabAttack})
 * and the right-click charge ({@code KineticWeapon.damageEntities -> stabAttack}) call
 * {@code weaponItem.hurtEnemy(livingTarget, this)}. Like the Superbia Integration knife, this hook
 * directly adds one {@code Float.MAX_VALUE} hit from {@link ModDamageTypes#riftSpear}; the
 * dedicated damage type bypasses armor, shields and invulnerability cooldown, while invulnerable
 * targets are still rejected and full Superbia armor still cancels the incoming damage event.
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
            target.hurt(ModDamageTypes.riftSpear(target.level(), player), Float.MAX_VALUE);
        }
        super.hurtEnemy(stack, target, attacker);
    }
}
