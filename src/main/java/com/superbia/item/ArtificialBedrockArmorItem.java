package com.superbia.item;

import com.superbia.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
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

    /** Whether this stack is an Artificial Bedrock Chestplate with an Elytra merged into it. */
    public static boolean hasElytra(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())
                && stack.has(DataComponents.GLIDER);
    }

    /**
     * Adds or removes the merged-Elytra marker without touching any other component.
     * Target 26.1.2's native elytra flight component is {@code DataComponents.GLIDER}.
     */
    public static void setElytra(ItemStack stack, boolean installed) {
        if (installed) {
            stack.set(DataComponents.GLIDER, Unit.INSTANCE);
        } else {
            stack.remove(DataComponents.GLIDER);
        }
    }
}
