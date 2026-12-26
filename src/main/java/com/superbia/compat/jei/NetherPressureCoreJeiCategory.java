package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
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

/** Target JEI category for the three pressure-cooker input recipes. */
public class NetherPressureCoreJeiCategory implements IRecipeCategory<NetherPressureCoreJeiCategory.CookerRecipe> {
    public record CookerRecipe(ItemStack input, int points) {}

    private static final int PAD = 2, SLOT = 18, ARROW_W = 22;
    private static final int CATALYST_X = PAD;
    private static final int INPUT_X = PAD + SLOT + 4;
    private static final int OUT_X = INPUT_X + SLOT + ARROW_W + 6;
    private static final int TEXT_X = OUT_X + SLOT + 8;
    private static final int WIDTH_PX = 264, HEIGHT_PX = 38;

    private final IDrawable arrow;
    private final IDrawable icon;

    public NetherPressureCoreJeiCategory(IGuiHelper helper) {
        this.arrow = helper.getRecipeArrow();
        this.icon = helper.createDrawableItemLike(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
    }

    @Override public IRecipeType<CookerRecipe> getRecipeType() { return SuperbiaJeiPlugin.NETHER_PRESSURE_CORE_JEI_TYPE; }
    @Override public Component getTitle() { return Component.translatable("jei.superbia.nether_pressure_core"); }
    @Override public IDrawable getIcon() { return this.icon; }
    @Override public int getWidth() { return WIDTH_PX; }
    @Override public int getHeight() { return HEIGHT_PX; }
    @Override public boolean isHandled(CookerRecipe recipe) { return true; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CookerRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(CATALYST_X, PAD).setStandardSlotBackground()
                .add(new ItemStack(ModItems.PRIDE_NETHERITE_CORE.get()));
        builder.addInputSlot(INPUT_X, PAD).setStandardSlotBackground().add(recipe.input());
        builder.addOutputSlot(OUT_X, PAD).setStandardSlotBackground().add(new ItemStack(Items.ANCIENT_DEBRIS));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, CookerRecipe recipe, IFocusGroup focuses) {
        extras.addDrawableWidget(this.arrow).setPosition(INPUT_X + SLOT + 3, PAD + 1);
        extras.addText(Component.translatable("jei.superbia.cooker.points", recipe.points()), TEXT_X, 3)
                .setColor(0xAA00AA).setShadow(false);
        extras.addText(Component.translatable("jei.superbia.cooker.target",
                        com.superbia.block.CookerCoreBlockEntity.TARGET), TEXT_X, 15)
                .setColor(0x555555).setShadow(false);
        extras.addText(Component.translatable("jei.superbia.cooker.lava"), TEXT_X, 27)
                .setColor(0xAA0000).setShadow(false);
    }
}
