package com.superbia.compat.jei;

import net.minecraft.world.item.ItemStack;

/**
 * 本源解析器的 JEI 展示配方：一种材料 → 一种核心。
 *
 * @param material 需要投入的材料
 * @param core     产出的核心
 */
public record OriginAnalystJeiRecipe(ItemStack material, ItemStack core) {
}
