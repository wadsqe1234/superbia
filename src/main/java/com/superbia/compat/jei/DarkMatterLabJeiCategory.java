package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.block.DarkMatterLabBlockEntity;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 暗物质实验室：单个配方页（必须放入微型人造黑洞作为催化剂）。
 *
 * <p>耗时文字读取 {@link DarkMatterLabBlockEntity#baseTicks()}（配置驱动，默认 300 秒/份）；
 * 面板尺寸由 {@code getBackground()} 精确控制。</p>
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
    public RecipeType<MachineInfo> getRecipeType() {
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
                    .addItemStack(new ItemStack(ModItems.TINY_BLACKHOLE.get()));
        }
        builder.addOutputSlot(OUT_X, SLOT_Y)
                .setStandardSlotBackground()
                .addItemStack(new ItemStack(ModItems.ARTIFICIAL_DARK_MATTER.get()));
    }

    @Override
    public void draw(MachineInfo recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        boolean fast = withCatalyst(recipe);
        this.arrow.draw(graphics, SLOT_X + SLOT + 4, SLOT_Y + 1);

        int ticks = DarkMatterLabBlockEntity.baseTicks();
        int seconds = ticks / 20;   // 换算成秒，文本更短
        graphics.drawString(font,
                Component.translatable("jei.superbia.lab.fast", seconds),
                TEXT_X, 2,
                color(ChatFormatting.DARK_PURPLE), false);
        graphics.drawString(font,
                Component.translatable("jei.superbia.lab.hint"),
                TEXT_X, 14, color(ChatFormatting.DARK_GRAY), false);
    }
}
