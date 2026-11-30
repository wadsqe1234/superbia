package com.superbia.compat.jei;

import com.superbia.ModBlocks;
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
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI：**下界高压锅多方块结构**的搭建预览。
 *
 * <p>共 4 条"配方"：</p>
 * <ul>
 *   <li>第 1 条：整体结构（三层并排展示，一眼看清 3×3×3）；</li>
 *   <li>第 2~4 条：逐层展示（底座 / 主体 / 顶盖，每层 3×3）。</li>
 * </ul>
 *
 * <p>在 JEI 里用翻页（左上/右上箭头）或滚轮即可一层层查看。</p>
 */
public class CookerStructureJeiCategory implements IRecipeCategory<CookerStructureJeiCategory.StructurePage> {

    /** index = 0 表示整体，1..3 表示第 1~3 层。 */
    public record StructurePage(int index) {}

    private static final int CELL = 18;
    private static final int PAD = 3;

    private final IGuiHelper guiHelper;
    private final IDrawable background;
    private final IDrawable icon;

    public CookerStructureJeiCategory(IGuiHelper guiHelper) {
        this.guiHelper = guiHelper;
        this.background = guiHelper.createBlankDrawable(width(), height());
        this.icon = guiHelper.createDrawableItemLike(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
    }

    /** 单层 3×3 的字符图，**按从下到上排列**：第 1 层（底座）→ 第 3 层（顶盖）。 */
    private static final String[][] LAYERS = {
            {"NNN", "NBN", "NNN"},   // 第 1 层（底座，y-1）
            {"NBN", "BCB", "NBN"},   // 第 2 层（主体，y=0，C = 核心）
            {"NNN", "NBN", "NNN"},   // 第 3 层（顶盖，y+1）
    };

    private static int width() {
        return PAD * 2 + 3 * (3 * CELL + 10);
    }

    private static int height() {
        return PAD * 2 + 3 * CELL + 22;
    }

    private static ItemStack itemFor(char c) {
        return switch (c) {
            case 'N' -> new ItemStack(Items.NETHER_BRICKS);
            case 'B' -> new ItemStack(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
            case 'C' -> new ItemStack(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get());
            default -> ItemStack.EMPTY;
        };
    }

    @Override
    public RecipeType<StructurePage> getRecipeType() {
        return SuperbiaJeiPlugin.COOKER_STRUCTURE_JEI_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.superbia.cooker_structure");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public int getWidth() {
        return width();
    }

    @Override
    public int getHeight() {
        return height();
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public boolean isHandled(StructurePage recipe) {
        return true;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, StructurePage page, IFocusGroup focuses) {
        // 只保留整体视图：三层并排（从左到右 = 第 1/2/3 层，即从下到上）
        for (int layer = 0; layer < 3; layer++) {
            int baseX = PAD + layer * (3 * CELL + 10);
            addLayerSlots(builder, LAYERS[layer], baseX, PAD + 10);
        }
    }

    private void addLayerSlots(IRecipeLayoutBuilder builder, String[] layer, int x0, int y0) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                ItemStack stack = itemFor(layer[row].charAt(col));
                if (stack.isEmpty()) {
                    continue;
                }
                builder.addInputSlot(x0 + col * CELL, y0 + row * CELL)
                        .setStandardSlotBackground()
                        .addItemStack(stack);
            }
        }
    }

    @Override
    public void draw(StructurePage page, IRecipeSlotsView slotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        int color = ChatFormatting.DARK_GRAY.getColor() == null ? 0x404040 : ChatFormatting.DARK_GRAY.getColor();

        for (int layer = 0; layer < 3; layer++) {
            int x = PAD + layer * (3 * CELL + 10);
            graphics.drawString(font,
                    Component.translatable("jei.superbia.cooker_structure.layer", layer + 1),
                    x, PAD, color, false);
        }
        graphics.drawString(font, Component.translatable("jei.superbia.cooker_structure.hint"),
                PAD, PAD + 10 + 3 * CELL + 3, 0x707070, false);
    }
}
