package com.superbia.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/**
 * 9x9 合成台的配方输入：81 个格子。
 *
 * {@link RecipeInput} 在 1.21.1 只有两个抽象方法（getItem / size），所以我们自己的输入类型
 * 可以做得极薄——配方匹配逻辑完全不依赖原版 CraftingInput 的 3x3 假设。
 */
public class PrideCraftingTableRecipeInput implements RecipeInput {
    private final ItemStack[] items;

    public PrideCraftingTableRecipeInput(ItemStack[] items) {
        this.items = items;
    }

    @Override
    public ItemStack getItem(int index) {
        return items[index];
    }

    @Override
    public int size() {
        return items.length;
    }
}
