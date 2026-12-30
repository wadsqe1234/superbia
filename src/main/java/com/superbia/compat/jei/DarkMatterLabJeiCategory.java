package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.block.DarkMatterLabBlockEntity;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Dark Matter Lab information page: Tiny Artificial Black Hole catalyst required, output Artificial Dark Matter.
 * The time text reads {@link DarkMatterLabBlockEntity#baseTicks()} (config-driven, default 6000 ticks = 300 s per unit).
 */
public class DarkMatterLabJeiCategory extends AbstractMachineCategory {
    private static final int SLOT_X = PAD;
    private static final int SLOT_Y = PAD;
    private static final int OUT_X = PAD + SLOT + 4 + ARROW_W + 4;
    private static final int TEXT_X = OUT_X + SLOT + 6;
    private static final int WIDTH_PX = 248;
    private static final int HEIGHT_PX = 26;

    private final IDrawable icon;

    public DarkMatterLabJeiCategory(IGuiHelper guiHelper) {
        super(guiHelper, WIDTH_PX, HEIGHT_PX);
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.DARK_MATTER_LAB_ITEM.get());
    }

    @Override
    public IRecipeType<MachineInfo> getRecipeType() {
        return SuperbiaJeiPlugin.DARK_MATTER_LAB_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.dark_matter_lab");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    private static boolean withCatalyst(MachineInfo recipe) {
        return "lab_fast".equals(recipe.id());
    }

    @Override
    protected void addSlots(IRecipeLayoutBuilder builder, MachineInfo recipe) {
        if (withCatalyst(recipe)) {
            builder.addInputSlot(SLOT_X, SLOT_Y)
                    .setStandardSlotBackground()
                    .add(new ItemStack(ModItems.TINY_BLACKHOLE.get()));
        }
        builder.addOutputSlot(OUT_X, SLOT_Y)
                .setStandardSlotBackground()
                .add(new ItemStack(ModItems.ARTIFICIAL_DARK_MATTER.get()));
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder extras, MachineInfo recipe, IFocusGroup focuses) {
        extras.addDrawableWidget(this.arrow).setPosition(SLOT_X + SLOT + 4, SLOT_Y + 1);
        int seconds = DarkMatterLabBlockEntity.baseTicks() / 20;
        extras.addText(Component.translatable("jei.superbia.lab.fast", seconds), TEXT_X, 2)
                .setColor(DARK_PURPLE).setShadow(false);
        extras.addText(Component.translatable("jei.superbia.lab.hint"), TEXT_X, 14)
                .setColor(DARK_GRAY).setShadow(false);
    }
}
