package com.superbia.compat.jei;

import net.minecraft.world.item.ItemStack;

/** JEI display recipe for the Origin Analyst: one material stack becomes one core stack. */
public record OriginAnalystJeiRecipe(ItemStack material, ItemStack core) {
}
