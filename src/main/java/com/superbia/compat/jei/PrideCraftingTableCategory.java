package com.superbia.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.superbia.ModBlocks;
import com.superbia.recipe.PrideCraftingTableRecipe;

import java.util.List;

/**
 * 傲慢工坊的 JEI 分类：把 9x9 网格按槽位画出来，再把配方 pattern 落在对应格子上。
 *
 * 尺寸：网格 9x18 = 162，四周各留 1px；右侧再留 20px 给产物格。
 * JEI 若觉得太大（面板放不下）会自动整体缩放，这是 JEI 的标准行为。
 */
public class PrideCraftingTableCategory implements IRecipeCategory<RecipeHolder<PrideCraftingTableRecipe>> {
    private static final int CELL = 18;
    private static final int GRID = 9;
    private static final int PAD = 1;

    /** 箭头宽度（JEI 的 recipeArrow 是 22x16）。 */
    private static final int ARROW_W = 22;
    private static final int GAP = 2;

    private static final int GRID_W = GRID * CELL;                       // 162
    private static final int WIDTH = PAD + GRID_W + GAP + ARROW_W + GAP + CELL + PAD;  // 206
    private static final int HEIGHT = PAD + GRID_W + PAD;                // 164

    /** 产物格放在第 5 行（中间行）右侧，与原版工作台一致。 */
    private static final int RESULT_Y = PAD + 4 * CELL;                  // 73
    private static final int RESULT_X = PAD + GRID_W + GAP + ARROW_W + GAP;  // 188
    private static final int ARROW_X = PAD + GRID_W + GAP;               // 165

    private final IGuiHelper guiHelper;
    private final IDrawable icon;

    public PrideCraftingTableCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
    }

    @Override
    public RecipeType<RecipeHolder<PrideCraftingTableRecipe>> getRecipeType() {
        return SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        // 独立标题键：方块改过名，复用旧键会显示成原始 key
        return Component.translatable("jei.superbia.pride_crafting_table");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    // 不要重写 getBackground()：JEI 19.76 里它已被标记为 deprecated/removal。
    // 尺寸改用 getWidth()/getHeight() 显式给出，空槽位在 draw() 里自己画。
    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<PrideCraftingTableRecipe> holder,
                          IFocusGroup focuses) {
        PrideCraftingTableRecipe recipe = holder.value();
        List<String> pattern = recipe.patternRows();

        for (int row = 0; row < pattern.size(); row++) {
            String line = pattern.get(row);
            for (int col = 0; col < line.length(); col++) {
                char key = line.charAt(col);
                if (key == ' ') {
                    continue;
                }
                Ingredient ingredient = recipe.ingredientFor(key);
                if (ingredient == null) {
                    continue;
                }
                // setStandardSlotBackground(): JEI 内部是 OffsetDrawable(slotDrawable, -1, -1)，
                // 也就是"框画在 (x-1,y-1)、物品画在 (x,y)"。不显式调用的话 JEI 不画框，
                // 而我们在 draw() 里按 (x,y) 画的框会让物品看起来偏左上 1px。
                builder.addInputSlot(PAD + col * CELL, PAD + row * CELL)
                        .setStandardSlotBackground()
                        .addIngredients(ingredient);
            }
        }

        // 产物格同样用标准底框（默认的 setOutputSlotBackground 是 -5,-5 的大亮框，会"溢出去"）
        builder.addOutputSlot(RESULT_X, RESULT_Y)
                .setStandardSlotBackground()
                .addItemStack(recipe.resultStack());
    }

    /**
     * 只给"配方没用到的空格子"画底框——用到的格子和产物格由 JEI 的
     * {@code setStandardSlotBackground()} 负责，重复画会错位。
     * 空格子也按 (x-1, y-1) 画，和 JEI 的约定保持一致。
     */
    @Override
    public void draw(RecipeHolder<PrideCraftingTableRecipe> recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        IDrawable slot = this.guiHelper.getSlotDrawable();
        List<String> pattern = recipe.value().patternRows();

        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                boolean used = row < pattern.size()
                        && col < pattern.get(row).length()
                        && pattern.get(row).charAt(col) != ' ';
                if (used) {
                    continue;
                }
                slot.draw(graphics, PAD + col * CELL - 1, PAD + row * CELL - 1);
            }
        }

        // 箭头放在网格与产物格之间的空隙里
        this.guiHelper.getRecipeArrow().draw(graphics, ARROW_X, RESULT_Y + 1);
    }

    @Override
    public boolean isHandled(RecipeHolder<PrideCraftingTableRecipe> recipe) {
        return true;
    }
}
