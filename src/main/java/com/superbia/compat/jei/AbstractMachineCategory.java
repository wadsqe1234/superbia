package com.superbia.compat.jei;

import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;

/** Shared geometry/drawables for target JEI 29.54 machine categories. */
public abstract class AbstractMachineCategory implements IRecipeCategory<MachineInfo> {
    protected static final int PAD = 2;
    protected static final int SLOT = 18;
    protected static final int ARROW_W = 22;
    protected static final int DARK_PURPLE = 0xAA00AA;
    protected static final int DARK_GRAY = 0x555555;

    protected final IGuiHelper guiHelper;
    protected final IDrawableStatic slotDrawable;
    protected final IDrawableStatic arrow;
    protected final int width;
    protected final int height;

    protected AbstractMachineCategory(IGuiHelper guiHelper, int width, int height) {
        this.guiHelper = guiHelper;
        this.width = width;
        this.height = height;
        this.slotDrawable = guiHelper.getSlotDrawable();
        this.arrow = guiHelper.getRecipeArrow();
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public boolean isHandled(MachineInfo recipe) {
        return true;
    }

    @Override
    public void setRecipe(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, MachineInfo recipe,
                          IFocusGroup focuses) {
        addSlots(builder, recipe);
    }

    protected abstract void addSlots(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, MachineInfo recipe);
}
