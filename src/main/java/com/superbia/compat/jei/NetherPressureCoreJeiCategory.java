package com.superbia.compat.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 下界高压锅的 JEI 分类。
 *
 * <p>每种原料一条配方：远古记忆核心（催化剂）+ 原料 → 远古残骸，
 * 并标出该原料贡献的压力值（下界岩 +1 / 玄武岩 +2 / 黑石 +4），满 256 点产出 1 个。</p>
 */
public class NetherPressureCoreJeiCategory implements IRecipeCategory<NetherPressureCoreJeiCategory.CookerRecipe> {

    /** 一条配方：原料 + 它贡献的压力。 */
    public record CookerRecipe(ItemStack input, int points) {}

    private static final int PAD = 2;
    private static final int SLOT = 18;
    private static final int ARROW_W = 22;

    private static final int CATALYST_X = PAD;
    private static final int INPUT_X = PAD + SLOT + 4;
    /** 原料 → 产物之间只保留一个箭头。 */
    private static final int OUT_X = INPUT_X + SLOT + ARROW_W + 6;
    private static final int TEXT_X = OUT_X + SLOT + 8;

    private static final int WIDTH_PX = 212;
    private static final int HEIGHT_PX = 38;

    private final IGuiHelper guiHelper;
    private final IDrawable background;
    private final IDrawable arrow;
    private final IDrawable icon;

    public NetherPressureCoreJeiCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.background = guiHelper.createBlankDrawable(WIDTH_PX, HEIGHT_PX);
        this.arrow = guiHelper.getRecipeArrow();
        this.icon = guiHelper.createDrawableItemLike(com.superbia.ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
    }

    @Override
    public RecipeType<CookerRecipe> getRecipeType() {
        return SuperbiaJeiPlugin.NETHER_PRESSURE_CORE_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.nether_pressure_core");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public int getWidth() {
        return WIDTH_PX;
    }

    @Override
    public int getHeight() {
        return HEIGHT_PX;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public boolean isHandled(CookerRecipe recipe) {
        return true;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CookerRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(CATALYST_X, PAD)
                .setStandardSlotBackground()
                .addItemStack(new ItemStack(com.superbia.ModItems.PRIDE_NETHERITE_CORE.get()));
        builder.addInputSlot(INPUT_X, PAD)
                .setStandardSlotBackground()
                .addItemStack(recipe.input());
        builder.addOutputSlot(OUT_X, PAD)
                .setStandardSlotBackground()
                .addItemStack(new ItemStack(Items.ANCIENT_DEBRIS));
    }

    @Override
    public void draw(CookerRecipe recipe, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        // 只在"原料 → 产物"之间画箭头（催化剂与原料之间不画，避免残留的灰色小箭头）
        this.arrow.draw(graphics, INPUT_X + SLOT + 3, PAD + 1);

        graphics.drawString(font, Component.translatable("jei.superbia.cooker.points", recipe.points()),
                TEXT_X, 3, color(ChatFormatting.DARK_PURPLE), false);
        graphics.drawString(font, Component.translatable("jei.superbia.cooker.lava"),
                TEXT_X, 27, color(ChatFormatting.DARK_RED), false);
        graphics.drawString(font, Component.translatable("jei.superbia.cooker.target",
                        com.superbia.block.NetherPressureCoreBlockEntity.TARGET),
                TEXT_X, 15, color(ChatFormatting.DARK_GRAY), false);
    }

    private static int color(ChatFormatting formatting) {
        return formatting.getColor() == null ? 0x404040 : formatting.getColor();
    }
}
