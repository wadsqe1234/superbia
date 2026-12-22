package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.menu.PrideCraftingTableMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** 傲慢工坊的客户端界面：只负责把背景图贴到 (leftPos, topPos)。 */
public class PrideCraftingTableScreen extends AbstractContainerScreen<PrideCraftingTableMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "textures/gui/pride_crafting_table.png");

    /** 贴图是 Minecraft 惯例的 256 宽画布，可见面板贴在其左上角。 */
    private static final int TEXTURE_WIDTH = 256;
    private static final int TEXTURE_HEIGHT = 278;

    public PrideCraftingTableScreen(PrideCraftingTableMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = PrideCraftingTableMenu.IMAGE_WIDTH;
        this.imageHeight = PrideCraftingTableMenu.IMAGE_HEIGHT;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = PrideCraftingTableMenu.GRID_X;
        this.inventoryLabelY = PrideCraftingTableMenu.INV_Y - 11;
    }

    /**
     * 大 GUI scale 下的兜底。
     *
     * 9x9 面板有 256 逻辑像素高；GUI scale 6 以上时 256*scale 会超过窗口高度，
     * {@code AbstractContainerScreen} 默认**居中**，于是上下各裁一半——产物格在顶部，
     * 会露一条边且点不到（槽位命中判定用同一坐标）。这里改成"顶对齐"，
     * 宁可裁底部快捷栏，也不让产物格出屏。
     */
    @Override
    protected void init() {
        super.init();
        if (this.imageHeight > this.height) {
            this.topPos = 0;
        }
    }

    /**
     * 注意：**不要**用 {@code blit(tex, x, y, u, v, w, h)} 那个 7 参重载。
     * 它的源码是 {@code this.blit(..., 256, 256)} —— 把贴图尺寸硬编码为 256x256；
     * 面板一旦不是 256x256，UV 就会按 /256 采样，画面被拉伸（218 宽会被拉成 256/218 = 1.17 倍），
     * 背景格子与 18px 的槽位随之错位。
     * 这里显式传入贴图尺寸，保证 1:1。
     */
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, this.leftPos, this.topPos, 0.0F, 0.0F,
                this.imageWidth, this.imageHeight, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** 星海终端皮肤：标题与物品栏标签使用亮色（原版默认深灰字在新面板上不可读）。 */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xE8F0FC, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xD2DDF0, false);
    }

    /**
     * 1.21.1 的 {@code AbstractContainerScreen.render} **不再**渲染槽位 tooltip，
     * 容器界面必须自己补一次，否则悬停物品看不到提示。
     */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
