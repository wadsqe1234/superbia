package com.superbia.client;

import com.superbia.menu.PrideCompressorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 傲慢凝聚器界面。
 *
 * 三段中轴对称：输入槽 48 / 进度条 77..98 / 产出槽 112（GUI 中心 88）。
 * 进度**不再**用贴图里的渐变条（会压住数字），而是直接在进度框内填充纯色条。
 */
public class PrideCompressorScreen extends AbstractContainerScreen<PrideCompressorMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/gui/pride_matter_compressor.png");

    /** 贴图画布尺寸（原版 GUI 约定 256x256，内容占左上角 176x166）。 */
    private static final int TEX_SIZE = 256;

    /** 进度框（与贴图一致）。 */
    private static final int BAR_X = 77;
    private static final int BAR_Y = 34;
    private static final int BAR_W = 22;
    private static final int BAR_H = 14;

    /** 进度填充色（青蓝，越满越亮）。 */
    private static final int BAR_FILL = 0xFF4FB6FF;

    public PrideCompressorScreen(PrideCompressorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);

        int progress = menu.getProgress();
        int target = Math.max(1, menu.getTarget());
        int filled = (int) ((long) (BAR_W - 2) * progress / target);   // 留 1px 内边距

        // 从左往右填充
        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            int x2 = x1 + filled;
            graphics.fill(x1, topPos + BAR_Y + 1, x2, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 原版容器界面的深灰字（0x404040），配浅色面板
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0x404040, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0x404040, false);

        // 进度数字：进度框正下方，居中（不遮挡任何元素）
        String text = menu.getProgress() + " / " + menu.getTarget();
        int x = (imageWidth - this.font.width(text)) / 2;
        graphics.drawString(this.font, text, x, 58, 0x404040, false);
    }

    /**
     * 1.21.1 的 {@code AbstractContainerScreen.render} **不再**自带槽位 tooltip
     * （NeoForm 源码里 render 方法内没有 renderTooltip 调用，改由 Screen 的
     * deferredTooltip 机制处理），容器界面必须自己补一次，否则悬停物品没有提示。
     */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
