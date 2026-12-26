package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One side-by-side three-layer construction preview for the pressure cooker. */
public class CookerStructureJeiCategory implements IRecipeCategory<CookerStructureJeiCategory.StructurePage> {
    public record StructurePage(int index) {}

    private static final int CELL = 18, PAD = 3;
    private static final String[][] LAYERS = {
            {"NNN", "NBN", "NNN"},
            {"NBN", "BCB", "NBN"},
            {"NNN", "NBN", "NNN"},
    };
    private final IDrawable icon;
    private static int width() { return PAD * 2 + 3 * (3 * CELL + 10); }
    private static int height() { return PAD * 2 + 3 * CELL + 22; }

    public CookerStructureJeiCategory(IGuiHelper helper) {
        this.icon = helper.createDrawableItemLike(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
    }

    private static ItemStack itemFor(char c) {
        return switch (c) {
            case 'N' -> new ItemStack(Items.NETHER_BRICKS);
            case 'B' -> new ItemStack(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
            case 'C' -> new ItemStack(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
            default -> ItemStack.EMPTY;
        };
    }

    @Override public IRecipeType<StructurePage> getRecipeType() { return SuperbiaJeiPlugin.COOKER_STRUCTURE_JEI_TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.superbia.cooker_structure"); }
    @Override public IDrawable getIcon() { return this.icon; }
    @Override public int getWidth() { return width(); }
    @Override public int getHeight() { return height(); }
    @Override public boolean isHandled(StructurePage recipe) { return true; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, StructurePage page, IFocusGroup focuses) {
        for (int layer = 0; layer < 3; layer++) {
            int baseX = PAD + layer * (3 * CELL + 10);
            addLayerSlots(builder, LAYERS[layer], baseX, PAD + 10);
        }
    }

    private void addLayerSlots(IRecipeLayoutBuilder builder, String[] layer, int x0, int y0) {
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            ItemStack stack = itemFor(layer[row].charAt(col));
            if (!stack.isEmpty()) builder.addInputSlot(x0 + col * CELL, y0 + row * CELL)
                    .setStandardSlotBackground().add(stack);
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, StructurePage page, IFocusGroup focuses) {
        for (int layer = 0; layer < 3; layer++) {
            int x = PAD + layer * (3 * CELL + 10);
            extras.addText(Component.translatable("jei.superbia.cooker_structure.layer", layer + 1), x, PAD)
                    .setColor(0x555555).setShadow(false);
        }
        extras.addText(Component.translatable("jei.superbia.cooker_structure.hint"), PAD, PAD + 10 + 3 * CELL + 3)
                .setColor(0x707070).setShadow(false);
    }
}
