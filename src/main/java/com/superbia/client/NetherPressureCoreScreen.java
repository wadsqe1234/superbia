package com.superbia.client;

import com.superbia.menu.NetherPressureCoreMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Nether pressure cooker screen, target extraction-based port of the legacy layout/animation. */
public class NetherPressureCoreScreen extends AbstractContainerScreen<NetherPressureCoreMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("superbia", "textures/gui/nether_pressure_core.png");
    private static final int TEX_SIZE = 256;
    private static final int BAR_X = 8, BAR_Y = 98, BAR_W = 160, BAR_H = 8, BAR_FILL = 0xFFFF9A4D;
    private static final int LAVA_X = 8, LAVA_Y = 30, LAVA_W = 12, LAVA_H = 64;
    private static final Identifier LAVA_TEX = Identifier.fromNamespaceAndPath("superbia", "textures/gui/cooker_lava.png");
    private static final int LAVA_FRAME_W = 10, LAVA_FRAME_H = 62, LAVA_FRAMES = 20;
    private static final long LAVA_FRAME_MS = 80L;
    private static final ItemStack DECO_INPUT_A = new ItemStack(Items.NETHERRACK);
    private static final ItemStack DECO_INPUT_B = new ItemStack(Items.BASALT);
    private static final ItemStack DECO_INPUT_C = new ItemStack(Items.BLACKSTONE);
    private static final ItemStack DECO_OUTPUT = new ItemStack(Items.ANCIENT_DEBRIS);

    public NetherPressureCoreScreen(NetherPressureCoreMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 190, 216);
        this.inventoryLabelY = 122;
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, TEX_SIZE, TEX_SIZE);
        int target = Math.max(1, menu.getTarget());
        int filled = (int) ((long) (BAR_W - 2) * menu.getProgress() / target);
        if (filled > 0) {
            int x1 = leftPos + BAR_X + 1;
            graphics.fill(x1, topPos + BAR_Y + 1, x1 + filled, topPos + BAR_Y + BAR_H - 1, BAR_FILL);
        }
        int lava = menu.getLava();
        int capacity = Math.max(1, com.superbia.block.CookerLavaStorage.CAPACITY);
        int inner = LAVA_H - 2;
        int lavaFill = (int) ((long) inner * lava / capacity);
        if (lavaFill > 0) {
            int frame = (int) ((Util.getMillis() / LAVA_FRAME_MS) % LAVA_FRAMES);
            int frameTop = frame * LAVA_FRAME_H;
            graphics.blit(RenderPipelines.GUI_TEXTURED, LAVA_TEX,
                    leftPos + LAVA_X + 1, topPos + LAVA_Y + 1 + (inner - lavaFill),
                    0.0F, (float) (frameTop + (LAVA_FRAME_H - lavaFill)), LAVA_FRAME_W, lavaFill,
                    LAVA_FRAME_W, LAVA_FRAME_H * LAVA_FRAMES);
        }
        for (int i = 1; i <= 3; i++) {
            int y = topPos + LAVA_Y + 1 + inner - (inner * i / 4);
            graphics.fill(leftPos + LAVA_X + LAVA_W - 4, y, leftPos + LAVA_X + LAVA_W - 1, y + 1, 0x99000000);
        }
        graphics.fill(leftPos + LAVA_X + LAVA_W - 4, topPos + LAVA_Y + 1, leftPos + LAVA_X + LAVA_W - 1, topPos + LAVA_Y + 2, 0x99000000);
        graphics.fill(leftPos + LAVA_X + LAVA_W - 4, topPos + LAVA_Y + inner, leftPos + LAVA_X + LAVA_W - 1, topPos + LAVA_Y + inner + 1, 0x99000000);
        renderDecoration(graphics);
        super.extractContents(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8F0FC, false);
        graphics.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFD2DDF0, false);
        String text = menu.getProgress() + " / " + menu.getTarget();
        int x = (imageWidth - this.font.width(text)) / 2;
        graphics.text(this.font, text, x, 112, 0xFFFFD9B0, false);
        if (!menu.hasCatalyst()) {
            String raw = Component.translatable("container.superbia.nether_pressure_core.need_catalyst").getString();
            int hw = this.font.width(raw);
            int maxWidth = imageWidth - 10;
            float scale = hw > maxWidth ? maxWidth / (float) hw : 1.0F;
            graphics.pose().pushMatrix();
            graphics.pose().translate(imageWidth / 2.0F, 22.0F);
            graphics.pose().scale(scale, scale);
            graphics.text(this.font, raw, -hw / 2, 0, 0xFFFFB199, false);
            graphics.pose().popMatrix();
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (isOverLava(mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(Component.translatable("gui.superbia.cooker.lava",
                    menu.getLava() + " / " + com.superbia.block.CookerLavaStorage.CAPACITY + " mB"), mouseX, mouseY);
        }
    }

    private void renderDecoration(GuiGraphicsExtractor graphics) {
        int cx = 99, cy = 73;
        long t = (Util.getMillis() / 50L) % 120L;
        ItemStack[] inputs = {DECO_INPUT_A, DECO_INPUT_B, DECO_INPUT_C};
        int[] startX = {34, 99, 160};
        if (t < 45) {
            float k = ease((float) t / 45.0F);
            for (int i = 0; i < 3; i++) {
                int x = Math.round(startX[i] + (cx - startX[i]) * k);
                int y = Math.round(58 + (cy - 58) * k);
                graphics.item(inputs[i], leftPos + x - 8, topPos + y - 8);
            }
        } else if (t < 85) {
            float k = (float) (t - 45) / 40.0F;
            float scale = 1.0F - 0.55F * k;
            int shake = (int) Math.round(Math.sin(t * 1.7F) * 1.5F * (1.0F - k));
            for (int i = 0; i < 3; i++) {
                var pose = graphics.pose();
                pose.pushMatrix();
                pose.translate((float) (leftPos + cx + shake + (i - 1) * 4), (float) (topPos + cy + (i % 2 == 0 ? -2 : 2)));
                pose.scale(scale, scale);
                pose.translate(-8.0F, -8.0F);
                graphics.item(inputs[i], 0, 0);
                pose.popMatrix();
            }
        } else {
            float k = (float) (t - 85) / 35.0F;
            float scale = 0.75F + 0.25F * Math.min(1.0F, k * 2.0F);
            float bob = (float) Math.sin(k * Math.PI * 2.0F) * 1.5F;
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate((float) (leftPos + cx), (float) (topPos + cy + bob));
            pose.scale(scale, scale);
            pose.translate(-8.0F, -8.0F);
            graphics.item(DECO_OUTPUT, 0, 0);
            pose.popMatrix();
        }
    }

    private static float ease(float x) { return x * x * (3.0F - 2.0F * x); }

    private boolean isOverLava(int mouseX, int mouseY) {
        int x = leftPos + LAVA_X, y = topPos + LAVA_Y;
        return mouseX >= x && mouseX < x + LAVA_W && mouseY >= y && mouseY < y + LAVA_H;
    }
}
