package com.superbia.client;

import com.superbia.block.OriginAnalystBlockEntity;
import com.superbia.menu.OriginAnalystMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Pride Origin Analyst screen, rewritten for target extraction-based GUI rendering. */
public class OriginAnalystScreen extends AbstractContainerScreen<OriginAnalystMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "superbia", "textures/gui/pride_origin_analyst.png");
    private static final int TEX_SIZE = 256;
    private static final int BAR_X = 44;
    private static final int BAR_Y = 52;
    private static final int BAR_W = 62;
    private static final int BAR_H = 10;
    private static final int BAR_FILL = 0xFF5FD6FF;

    public OriginAnalystScreen(OriginAnalystMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 186);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F,
                imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);
        int filled = (int) ((long) (BAR_W - 2) * menu.getProgress() / menu.getTarget());
        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            graphics.fill(x1, topPos + BAR_Y + 1, x1 + filled, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }
        super.extractContents(graphics, mouseX, mouseY, partialTick);
        // Preview sits above the output slot; draw after the target's relative-pose content.
        int idx = menu.getRecipeIndex();
        if (idx >= 0) {
            ItemStack preview = new ItemStack(OriginAnalystBlockEntity.CONVERSIONS[idx][1]);
            graphics.item(preview, leftPos + 140, topPos + 9);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8F0FC, false);
        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                0xFFD2DDF0, false);
        String progress = Component.translatable("gui.superbia.origin_analyst.progress",
                menu.getProgress(), menu.getTarget()).getString();
        drawFitted(graphics, progress, 44, 68, imageWidth - 6 - 44, 0xFFD8F4FF);
        if (menu.getProgress() >= menu.getTarget()) {
            String hint = Component.translatable("gui.superbia.origin_analyst.need_blackhole").getString();
            drawFitted(graphics, hint, 44, 80, imageWidth - 6 - 44, 0xFFFFB0E6);
        }
    }

    private void drawFitted(GuiGraphicsExtractor graphics, String raw, int x, int y, int maxWidth, int color) {
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.text(this.font, raw, x, y, color, false);
            return;
        }
        float scale = maxWidth / (float) width;
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) x, (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, raw, 0, 0, color, false);
        graphics.pose().popMatrix();
    }
}
