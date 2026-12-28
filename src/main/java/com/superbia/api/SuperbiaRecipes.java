package com.superbia.api;

import com.superbia.ModRecipes;
import net.minecraft.world.item.crafting.RecipeType;

/** 核心自定义配方类型的只读访问。 */
public final class SuperbiaRecipes {
    private SuperbiaRecipes() {}

    /**
     * 9×9 精密物质工作台的有序（shaped）配方类型；配方数据可按原版 {@code Recipe} 接口读取。
     */
    public static RecipeType<?> prideCraftingTableType() {
        return ModRecipes.prideForgeType();
    }

    /**
     * 9×9 精密物质工作台的无序（shapeless）配方类型。每条配方的 {@code getIngredients()}
     * 给出所需原料，顺序不代表摆放位置；非空输入槽数量必须与原料数一致。
     */
    public static RecipeType<?> prideCraftingTableShapelessType() {
        return ModRecipes.prideForgeShapelessType();
    }
}
