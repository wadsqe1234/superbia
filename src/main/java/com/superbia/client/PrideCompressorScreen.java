package com.superbia.client;

import com.superbia.menu.PrideCompressorMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Pride Matter Compressor container screen, target extraction-based rendering. */
public class PrideCompressorScreen extends AbstractContainerScreen<PrideCompressorMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "superbia", "textures/gui/pride_matter_compressor.png");
    private static final int TEX_SIZE = 256;
    private static final int BAR_X = 77;
    private static final int BAR_Y = 34;
    private static final int BAR_W = 22;
    private static final int BAR_H = 14;
    private static final int BAR_FILL = 0xFF4FB6FF;

    public PrideCompressorScreen(PrideCompressorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F,
                imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);
        int progress = menu.getProgress();
        int target = Math.max(1, menu.getTarget());
        int filled = (int) ((long) (BAR_W - 2) * progress / target);
        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            graphics.fill(x1, topPos + BAR_Y + 1, x1 + filled, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8F0FC, false);
        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0xFFD2DDF0, false);
        String text = menu.getProgress() + " / " + menu.getTarget();
        int x = (imageWidth - this.font.width(text)) / 2;
        graphics.text(this.font, text, x, 58, 0xFFD8EFFF, false);
    }
}
