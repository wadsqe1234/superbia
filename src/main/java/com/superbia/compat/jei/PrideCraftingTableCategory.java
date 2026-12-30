package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.recipe.PrideCraftingTableRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;

/**
 * 9x9 Pride crafting category for JEI 29.54. All 81 input slots are added row-major
 * (including blanks) so recipe transfer maps slots 0..80 to menu slots 0..80. The shaped
 * recipe's trimmed material footprint is shown centred in the preview; matching is unaffected.
 */
public class PrideCraftingTableCategory implements IRecipeCategory<RecipeHolder<PrideCraftingTableRecipe>> {
    private static final int CELL = 18;
    private static final int GRID = 9;
    private static final int PAD = 1;
    private static final int ARROW_W = 22;
    private static final int GAP = 2;
    private static final int GRID_W = GRID * CELL;
    private static final int WIDTH = PAD + GRID_W + GAP + ARROW_W + GAP + CELL + PAD;
    private static final int HEIGHT = PAD + GRID_W + PAD;
    private static final int RESULT_Y = PAD + 4 * CELL;
    private static final int RESULT_X = PAD + GRID_W + GAP + ARROW_W + GAP;
    private static final int ARROW_X = PAD + GRID_W + GAP;

    private final IGuiHelper guiHelper;
    private final IDrawable icon;

    public PrideCraftingTableCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
    }

    @Override
    public IRecipeHolderType<PrideCraftingTableRecipe> getRecipeType() {
        return SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.pride_crafting_table");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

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
                IRecipeSlotBuilder slot = builder.addInputSlot(PAD + col * CELL, PAD + row * CELL)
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
                    slot.add(ingredient);
                    int cost = recipe.durabilityCost(key);
                    if (cost > 0) {
                        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                                Component.translatable("jei.superbia.pride_crafting_table.durability_cost", cost)
                                        .withStyle(ChatFormatting.DARK_AQUA)));
                    }
                    ItemStack remainder = recipe.explicitRemainder(key);
                    if (!remainder.isEmpty()) {
                        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                                Component.translatable("jei.superbia.pride_crafting_table.remainder",
                                        remainder.getHoverName()).withStyle(ChatFormatting.DARK_AQUA)));
                    }
                }
            }
        }
        builder.addOutputSlot(RESULT_X, RESULT_Y)
                .setStandardSlotBackground()
                .add(recipe.resultStack());
    }

    @Override
    public void draw(RecipeHolder<PrideCraftingTableRecipe> recipe, IRecipeSlotsView slotsView,
                     GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        this.guiHelper.getRecipeArrow().draw(graphics, ARROW_X, RESULT_Y + 1);
    }

    @Override
    public boolean isHandled(RecipeHolder<PrideCraftingTableRecipe> recipe) {
        return true;
    }
}
