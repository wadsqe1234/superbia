package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.recipe.PrideShapelessRecipe;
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

import java.util.List;

/**
 * JEI category for 9x9 shapeless recipes. The full 9x9 slot layout is registered (81 recipe slots
 * in row-major order) so the standard 9x9 recipe transfer handler can move ingredients into the
 * menu. Shapeless ingredients are deliberately shown starting from the top-left (leading slots in
 * row-major order); only shaped recipes use visual centring. Matching itself ignores positions.
 */
public class PrideShapelessCraftingCategory
        implements IRecipeCategory<RecipeHolder<PrideShapelessRecipe>> {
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

    public PrideShapelessCraftingCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get());
    }

    @Override
    public RecipeType<RecipeHolder<PrideShapelessRecipe>> getRecipeType() {
        return SuperbiaJeiPlugin.PRIDE_CRAFTING_TABLE_SHAPELESS_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.pride_crafting_table_shapeless");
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
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<PrideShapelessRecipe> holder,
                          IFocusGroup focuses) {
        PrideShapelessRecipe recipe = holder.value();
        List<Ingredient> ingredients = recipe.ingredients();
        int next = 0;
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                IRecipeSlotBuilder slot = builder
                        .addInputSlot(PAD + col * CELL, PAD + row * CELL)
                        .setStandardSlotBackground();
                if (next < ingredients.size()) {
                    int ingredientIndex = next++;
                    slot.addIngredients(ingredients.get(ingredientIndex));
                    int cost = recipe.durabilityCost(ingredientIndex);
                    if (cost > 0) {
                        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(
                                Component.translatable("jei.superbia.pride_crafting_table.durability_cost", cost)
                                        .withStyle(ChatFormatting.DARK_AQUA)));
                    }
                    var remainder = recipe.explicitRemainder(ingredientIndex);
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
                .addItemStack(recipe.resultStack());
    }

    @Override
    public void draw(RecipeHolder<PrideShapelessRecipe> recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        this.guiHelper.getRecipeArrow().draw(graphics, ARROW_X, RESULT_Y + 1);
    }

    @Override
    public boolean isHandled(RecipeHolder<PrideShapelessRecipe> recipe) {
        return true;
    }
}
