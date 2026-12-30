package com.superbia.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.superbia.ModBlocks;
import com.superbia.recipe.PrideCraftingTableRecipe;

import java.util.List;

/**
 * 傲慢工坊的 JEI 分类：把 9x9 网格按槽位画出来，并把配方的可见材料形状居中落在网格上。
 * 配方 JSON 的原始 pattern 可能带排版留白或偏在角落；JEI 预览只展示裁剪后的真实形状并居中，
 * 与终端图鉴一致。匹配仍允许该形状在 9x9 任意平移，不受居中显示影响。
 *
 * 尺寸：网格 9x18 = 162，四周各留 1px；右侧再留 20px 给产物格。
 * JEI 若觉得太大（面板放不下）会自动整体缩放，这是 JEI 的标准行为。
 *
 * <p>所有 81 个输入格都必须按行优先顺序添加（包括空格子），这样 JEI 的“转移物品”
 * 才能把配方槽位与菜单槽位 0..80 一一对应。</p>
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
        // Display-only centring of the trimmed material footprint (e.g. 5x5 recipes start at row 2, col 2).
        List<String> pattern = recipe.centeredPattern();

        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                // setStandardSlotBackground(): JEI 内部是 OffsetDrawable(slotDrawable, -1, -1)，
                // 也就是"框画在 (x-1,y-1)、物品画在 (x,y)"。空格子也要加槽位，供配方转移对应。
                IRecipeSlotBuilder slot = builder
                        .addInputSlot(PAD + col * CELL, PAD + row * CELL)
                        .setStandardSlotBackground();
                if (row >= pattern.size() || col >= pattern.get(row).length()) {
                    continue;
                }
                char key = pattern.get(row).charAt(col);
                if (key == ' ') {
                    continue;
                }
                Ingredient ingredient = recipe.ingredientFor(key);
                if (ingredient != null) {
                    slot.addIngredients(ingredient);
                    int cost = recipe.durabilityCost(key);
                    if (cost > 0) {
                        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                                Component.translatable("jei.superbia.pride_crafting_table.durability_cost", cost)
                                        .withStyle(ChatFormatting.DARK_AQUA)));
                    }
                    var remainder = recipe.explicitRemainder(key);
                    if (!remainder.isEmpty()) {
                        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                                Component.translatable("jei.superbia.pride_crafting_table.remainder",
                                        remainder.getHoverName()).withStyle(ChatFormatting.DARK_AQUA)));
                    }
                }
            }
        }

        // 产物格同样用标准底框（默认的 setOutputSlotBackground 是 -5,-5 的大亮框，会"溢出去"）
        builder.addOutputSlot(RESULT_X, RESULT_Y)
                .setStandardSlotBackground()
                .addItemStack(recipe.resultStack());
    }

    /** 所有输入格/产物格的底框都由 {@code setStandardSlotBackground()} 绘制，这里只画箭头。 */
    @Override
    public void draw(RecipeHolder<PrideCraftingTableRecipe> recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        // 箭头放在网格与产物格之间的空隙里
        this.guiHelper.getRecipeArrow().draw(graphics, ARROW_X, RESULT_Y + 1);
    }

    @Override
    public boolean isHandled(RecipeHolder<PrideCraftingTableRecipe> recipe) {
        return true;
    }
}
