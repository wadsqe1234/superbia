package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.SuperbiaConfig;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;

/** Origin Analyst: one material becomes one core, with configured material count per core. */
public class OriginAnalystJeiCategory implements IRecipeCategory<OriginAnalystJeiRecipe> {
    private static final int PAD = 2;
    private static final int SLOT = 18;
    private static final int ARROW_X = PAD + SLOT + 4;
    private static final int ARROW_W = 22;
    private static final int OUT_X = ARROW_X + ARROW_W + 4;
    private static final int TEXT_X = OUT_X + SLOT + 6;
    private static final int WIDTH = 252;
    private static final int HEIGHT = 26;
    private static final int DARK_PURPLE = 0xAA00AA;
    private static final int DARK_GRAY = 0x555555;

    private final IDrawable arrow;
    private final IDrawable icon;

    public OriginAnalystJeiCategory(IGuiHelper guiHelper) {
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.ORIGIN_ANALYST_ITEM.get());
    }

    @Override
    public IRecipeType<OriginAnalystJeiRecipe> getRecipeType() {
        return SuperbiaJeiPlugin.ORIGIN_ANALYST_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.pride_origin_analyst");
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
    public void setRecipe(IRecipeLayoutBuilder builder, OriginAnalystJeiRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(PAD, PAD)
                .setStandardSlotBackground()
                .add(recipe.material());
        builder.addOutputSlot(OUT_X, PAD)
                .setStandardSlotBackground()
                .add(recipe.core());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, OriginAnalystJeiRecipe recipe,
                                   IFocusGroup focuses) {
        extras.addDrawableWidget(this.arrow).setPosition(ARROW_X, PAD + 1);
        int need = SuperbiaConfig.originAnalystItemsPerCore();
        extras.addText(Component.translatable("jei.superbia.origin_analyst.line1", need), TEXT_X, 2)
                .setColor(DARK_PURPLE).setShadow(false);
        extras.addText(Component.translatable("jei.superbia.origin_analyst.line2"), TEXT_X, 14)
                .setColor(DARK_GRAY).setShadow(false);
    }
}
