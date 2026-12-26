package com.superbia.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * Superbia armor. Since 26.1.2 armor stats, equipping and the rendered equipment asset live in data
 * components populated at registration. This subclass only keeps the per-piece gameplay hooks.
 */
public class SuperbiaArmorItem extends Item {
    private final ArmorType type;

    public SuperbiaArmorItem(ArmorMaterial material, ArmorType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    /** Any piece keeps piglins neutral, as with gold armor. */
    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return true;
    }

    /** Boots let the wearer walk on powdered snow, as with leather boots. */
    @Override
    public boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
        return this.type == ArmorType.BOOTS;
    }

    /**
     * Target replacement for the removed isEnderMask hook. Only the helmet hides the wearer's gaze
     * from endermen, matching the upstream piece-specific rule.
     */
    @Override
    public boolean isGazeDisguise(ItemStack stack, Player player, LivingEntity entity) {
        return this.type == ArmorType.HELMET && entity instanceof EnderMan;
    }

    /** Enchanted armor from an anvil must not display the enchantment glint. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }
}
