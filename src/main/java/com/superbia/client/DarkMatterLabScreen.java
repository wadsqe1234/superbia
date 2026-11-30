package com.superbia.client;

import com.superbia.menu.DarkMatterLabMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * 暗物质实验室界面：催化剂槽 + 产出槽 + 进度条 + 倒计时文字。
 */
public class DarkMatterLabScreen extends AbstractContainerScreen<DarkMatterLabMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/gui/dark_matter_lab.png");
    private static final int TEX_SIZE = 256;

    private static final int BAR_X = 77;
    private static final int BAR_Y = 34;
    private static final int BAR_W = 22;
    private static final int BAR_H = 14;
    private static final int BAR_FILL = 0xFFA45CFF;   // 紫色填充

    public DarkMatterLabScreen(DarkMatterLabMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);

        int filled = (int) ((long) (BAR_W - 2) * menu.getProgress() / menu.getTarget());
        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            graphics.fill(x1, topPos + BAR_Y + 1, x1 + filled, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0x404040, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0x404040, false);

        String time = Component.translatable("gui.superbia.dark_matter_lab.remaining", menu.getRemainingSeconds())
                .getString();
        int x = (imageWidth - this.font.width(time)) / 2;
        graphics.drawString(this.font, time, x, 58, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
