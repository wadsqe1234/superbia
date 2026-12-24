package com.superbia.client;

import com.superbia.block.OriginAnalystBlockEntity;
import com.superbia.menu.OriginAnalystMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 本源解析器界面：材料槽 → 进度条 ← 黑洞槽，右侧产出槽；底部显示进度与提示。
 */
public class OriginAnalystScreen extends AbstractContainerScreen<OriginAnalystMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/gui/pride_origin_analyst.png");
    private static final int TEX_SIZE = 256;

    private static final int BAR_X = 44;
    private static final int BAR_Y = 52;
    private static final int BAR_W = 62;
    private static final int BAR_H = 10;
    private static final int BAR_FILL = 0xFF5FD6FF;

    public OriginAnalystScreen(OriginAnalystMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 186;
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

        // 产物预览：放在产出槽上方，材料未锁定时不显示
        int idx = menu.getRecipeIndex();
        if (idx >= 0) {
            ItemStack preview = new ItemStack(OriginAnalystBlockEntity.CONVERSIONS[idx][1]);
            graphics.renderItem(preview, leftPos + 140, topPos + 9);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xE8F0FC, false);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0xD2DDF0, false);

        String progress = Component.translatable("gui.superbia.origin_analyst.progress",
                menu.getProgress(), menu.getTarget()).getString();
        drawFitted(graphics, progress, 44, 68, imageWidth - 6 - 44, 0xD8F4FF);

        if (menu.getProgress() >= menu.getTarget()) {
            String hint = Component.translatable("gui.superbia.origin_analyst.need_blackhole").getString();
            drawFitted(graphics, hint, 44, 80, imageWidth - 6 - 44, 0xFFB0E6);
        }
    }

    private void drawFitted(GuiGraphics graphics, String raw, int x, int y, int maxWidth, int color) {
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.drawString(this.font, raw, x, y, color, false);
            return;
        }
        float scale = maxWidth / (float) width;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, raw, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
