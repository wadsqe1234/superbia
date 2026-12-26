package com.superbia.item;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

/**
 * Artificial bedrock bow. Target BowItem handles drawing, ammo consumption and enchantment
 * effects; this subclass only doubles the freshly-created ordinary arrow's base damage (2 -> 4).
 */
public class ArtificialBedrockBowItem extends BowItem {
    public static final double BASE_DAMAGE = 4.0D;

    public ArtificialBedrockBowItem(Properties properties) {
        super(properties);
    }

    @Override
    public AbstractArrow customArrow(AbstractArrow arrow, ItemStack projectileStack, ItemStack weaponStack) {
        AbstractArrow result = super.customArrow(arrow, projectileStack, weaponStack);
        if (result instanceof Arrow) {
            // Enchantment power/flame/infinity are applied by the target projectile pipeline;
            // only the base differs from a vanilla bow arrow.
            result.setBaseDamage(BASE_DAMAGE);
        }
        return result;
    }
}
