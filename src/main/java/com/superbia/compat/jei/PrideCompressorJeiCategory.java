package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Any configured number of items become one Tiny Artificial Black Hole. */
public class PrideCompressorJeiCategory extends AbstractMachineCategory {
    private static final int INPUT_X = PAD;
    private static final int INPUT_Y = PAD;
    private static final int OUT_X = PAD + SLOT + 4 + ARROW_W + 4;
    private static final int TEXT_X = OUT_X + SLOT + 6;
    private static final int WIDTH_PX = 220;
    private static final int HEIGHT_PX = 26;

    private final IDrawable icon;

    public PrideCompressorJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, WIDTH_PX, HEIGHT_PX);
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.PRIDE_COMPRESSOR_ITEM.get());
    }

    @Override
    public IRecipeType<MachineInfo> getRecipeType() {
        return SuperbiaJeiPlugin.PRIDE_COMPRESSOR_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.pride_matter_compressor");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    protected void addSlots(IRecipeLayoutBuilder builder, MachineInfo recipe) {
        builder.addOutputSlot(OUT_X, INPUT_Y)
                .setStandardSlotBackground()
                .add(new ItemStack(ModItems.TINY_BLACKHOLE.get()));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, MachineInfo recipe, IFocusGroup focuses) {
        // Any-item input has no finite ingredient list, so draw its slot and question mark.
        extras.addDrawableWidget(this.slotDrawable).setPosition(INPUT_X - 1, INPUT_Y - 1);
        extras.addText(Component.literal("?"), INPUT_X + 5, INPUT_Y + 5)
                .setColor(0xFF9A9A9A).setShadow(false);
        extras.addDrawableWidget(this.arrow).setPosition(INPUT_X + SLOT + 4, INPUT_Y + 1);
        int required = com.superbia.SuperbiaConfig.compressorItemsPerOutput();
        extras.addText(Component.translatable("jei.superbia.compressor.line1", required), TEXT_X, 2)
                .setColor(DARK_PURPLE).setShadow(false);
        extras.addText(Component.translatable("jei.superbia.compressor.line2", required), TEXT_X, 14)
                .setColor(DARK_GRAY).setShadow(false);
    }
}
