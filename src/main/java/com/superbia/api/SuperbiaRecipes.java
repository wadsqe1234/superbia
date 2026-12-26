package com.superbia.api;

import com.superbia.ModRecipes;
import net.minecraft.world.item.crafting.RecipeType;

/** 核心自定义配方类型的只读访问。 */
public final class SuperbiaRecipes {
    private SuperbiaRecipes() {}

    /** 9×9 精密物质工作台配方类型；配方数据可按原版 {@code Recipe} 接口读取。 */
    public static RecipeType<?> prideCraftingTableType() {
        return ModRecipes.prideForgeType();
    }
}
