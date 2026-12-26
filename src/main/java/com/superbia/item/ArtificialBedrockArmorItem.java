package com.superbia.item;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

/**
 * Artificial bedrock armor. Enchantability, armor/toughness and the +20% per-piece knockback
 * resistance are installed as target data components in ModItems; this class keeps piglin neutrality.
 */
public class ArtificialBedrockArmorItem extends Item {
    public ArtificialBedrockArmorItem(ArmorMaterial material, ArmorType type, Properties properties) {
        super(properties);
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return true;
    }
}
