package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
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
 * 物质凝聚器：投入**任意物品共配置要求数量（默认 2560 个）** → 产出 1 个「微型人造黑洞」。
 *
 * 产物槽用 JEI 的 output slot 注册（按 R 可反查），输入槽手绘成 "?"。
 */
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
    public RecipeType<MachineInfo> getRecipeType() {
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
                .addItemStack(new ItemStack(ModItems.TINY_BLACKHOLE.get()));
    }

    @Override
    public void draw(MachineInfo recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        // 输入槽（任意物品）
        this.slotDrawable.draw(graphics, INPUT_X - 1, INPUT_Y - 1);
        graphics.drawString(font, "?", INPUT_X + 5, INPUT_Y + 5, 0xFF9A9A9A, false);
        // 箭头
        this.arrow.draw(graphics, INPUT_X + SLOT + 4, INPUT_Y + 1);
        // 两行说明
        graphics.drawString(font, Component.translatable("jei.superbia.compressor.line1",
                        com.superbia.SuperbiaConfig.compressorItemsPerOutput()),
                TEXT_X, 2, color(ChatFormatting.DARK_PURPLE), false);
        graphics.drawString(font, Component.translatable("jei.superbia.compressor.line2",
                        com.superbia.SuperbiaConfig.compressorItemsPerOutput()),
                TEXT_X, 14, color(ChatFormatting.DARK_GRAY), false);
    }
}
