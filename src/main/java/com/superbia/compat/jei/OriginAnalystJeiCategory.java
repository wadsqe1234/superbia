package com.superbia.compat.jei;

import com.superbia.ModBlocks;
import com.superbia.SuperbiaConfig;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 本源解析器的 JEI 分类：一条配方 = 一种材料 → 一种核心。
 *
 * 文字写明「材料 ×N + 1 人造黑洞」，N 来自配置（`items_per_core`）。
 */
public class OriginAnalystJeiCategory implements IRecipeCategory<OriginAnalystJeiRecipe> {
    private static final int PAD = 2;
    private static final int SLOT = 18;
    private static final int ARROW_X = PAD + SLOT + 4;
    private static final int ARROW_W = 22;
    private static final int OUT_X = ARROW_X + ARROW_W + 4;
    private static final int TEXT_X = OUT_X + SLOT + 6;

    private static final int WIDTH = 196;
    private static final int HEIGHT = 26;

    private final IGuiHelper guiHelper;
    private final IDrawable background;
    private final IDrawable slotDrawable;
    private final IDrawable arrow;
    private final IDrawable icon;

    public OriginAnalystJeiCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.slotDrawable = guiHelper.getSlotDrawable();
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.ORIGIN_ANALYST_ITEM.get());
    }

    @Override
    public RecipeType<OriginAnalystJeiRecipe> getRecipeType() {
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
    public IDrawable getBackground() {
        return background;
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
    public void setRecipe(IRecipeLayoutBuilder builder, OriginAnalystJeiRecipe recipe,
                          mezz.jei.api.recipe.IFocusGroup focuses) {
        builder.addInputSlot(PAD, PAD)
                .setStandardSlotBackground()
                .addItemStack(recipe.material());
        builder.addOutputSlot(OUT_X, PAD)
                .setStandardSlotBackground()
                .addItemStack(recipe.core());
    }

    @Override
    public void draw(OriginAnalystJeiRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        this.arrow.draw(graphics, ARROW_X, PAD + 1);
        int need = SuperbiaConfig.originAnalystItemsPerCore();
        graphics.drawString(font,
                Component.translatable("jei.superbia.origin_analyst.line1", need),
                TEXT_X, 2, ChatFormatting.DARK_PURPLE.getColor(), false);
        graphics.drawString(font,
                Component.translatable("jei.superbia.origin_analyst.line2"),
                TEXT_X, 14, ChatFormatting.DARK_GRAY.getColor(), false);
    }

    @Override
    public boolean isHandled(OriginAnalystJeiRecipe recipe) {
        return true;
    }
}
