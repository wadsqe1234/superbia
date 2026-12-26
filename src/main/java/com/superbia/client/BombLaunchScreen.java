package com.superbia.client;

import com.superbia.bomb.BombLaunchPayload;
import com.superbia.bomb.NukeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** 不稳定星辰物质湮灭弹的坐标发射界面：输入 X、Z、选择是否破坏方块后点击发射。 */
public class BombLaunchScreen extends Screen {
    private static final int PANEL_W = 244;
    private static final int PANEL_H = 176;
    private final boolean destructionAllowed;
    private boolean destroyBlocks;
    private EditBox xInput;
    private EditBox zInput;
    private Button destroyToggle;
    private Component feedback;
    private int left;
    private int top;

    public BombLaunchScreen(boolean destructionAllowed) {
        super(Component.translatable("gui.superbia.bomb.title"));
        this.destructionAllowed = destructionAllowed;
        this.destroyBlocks = destructionAllowed;
    }

    public static void open(boolean destructionAllowed) {
        Minecraft.getInstance().setScreen(new BombLaunchScreen(destructionAllowed));
    }

    @Override
    protected void init() {
        this.left = (this.width - PANEL_W) / 2;
        this.top = (this.height - PANEL_H) / 2;
        this.feedback = null;
        this.destroyBlocks = this.destructionAllowed;
        Component xLabel = Component.translatable("gui.superbia.bomb.x");
        Component zLabel = Component.translatable("gui.superbia.bomb.z");
        int fieldX = Math.max(left + 74, left + 24 + Math.max(this.font.width(xLabel), this.font.width(zLabel)));
        int fieldW = Math.max(80, left + PANEL_W - 10 - fieldX);
        this.xInput = new EditBox(this.font, fieldX, top + 34, fieldW, 20,
                Component.translatable("gui.superbia.bomb.x"));
        this.zInput = new EditBox(this.font, fieldX, top + 60, fieldW, 20,
                Component.translatable("gui.superbia.bomb.z"));
        for (EditBox box : new EditBox[]{xInput, zInput}) {
            box.setMaxLength(12);
            box.setFilter(text -> text.isEmpty() || text.equals("-") || text.matches("-?\\d{1,9}"));
            box.setHint(Component.literal("0"));
            this.addRenderableWidget(box);
        }
        this.destroyToggle = Button.builder(destroyLabel(), b -> toggleDestroy())
                .bounds(left + (PANEL_W - 204) / 2, top + 90, 204, 20).build();
        this.destroyToggle.active = this.destructionAllowed;
        this.addRenderableWidget(this.destroyToggle);
        this.addRenderableWidget(Button.builder(Component.translatable("gui.superbia.bomb.launch"), b -> launch())
                .bounds(left + (PANEL_W - 104) / 2, top + 116, 104, 20).build());
        this.setInitialFocus(this.xInput);
    }

    private Component destroyLabel() {
        if (!destructionAllowed) {
            return Component.translatable("gui.superbia.bomb.destroy_locked");
        }
        return Component.translatable(destroyBlocks ? "gui.superbia.bomb.destroy_on" : "gui.superbia.bomb.destroy_off");
    }

    private void toggleDestroy() {
        if (!destructionAllowed) {
            return;
        }
        this.destroyBlocks = !this.destroyBlocks;
        this.destroyToggle.setMessage(destroyLabel());
    }

    private void launch() {
        int x;
        int z;
        try {
            x = Integer.parseInt(xInput.getValue().trim());
            z = Integer.parseInt(zInput.getValue().trim());
        } catch (NumberFormatException e) {
            this.feedback = Component.translatable("gui.superbia.bomb.invalid");
            return;
        }
        if (x < -BombLaunchPayload.MAX_COORD || x > BombLaunchPayload.MAX_COORD
                || z < -BombLaunchPayload.MAX_COORD || z > BombLaunchPayload.MAX_COORD) {
            this.feedback = Component.translatable("gui.superbia.bomb.out_of_range");
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            double dx = x + 0.5D - player.getX();
            double dz = z + 0.5D - player.getZ();
            double range = NukeConstants.LAUNCH_RANGE;
            if (dx * dx + dz * dz > range * range) {
                this.feedback = Component.translatable("gui.superbia.bomb.too_far");
                return;
            }
        }
        ClientPacketDistributor.sendToServer(new BombLaunchPayload(x, z, destructionAllowed && destroyBlocks));
        this.onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left - 2, top - 2, left + PANEL_W + 2, top + PANEL_H + 2, 0xFF14161C);
        graphics.fill(left, top, left + PANEL_W, top + PANEL_H, 0xFF1A1E26);
        graphics.outline(left, top, PANEL_W, PANEL_H, 0xFF6C80A0);
        graphics.fill(left + 1, top + 1, left + PANEL_W - 1, top + 21, 0xFF232936);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int cx = left + PANEL_W / 2;
        graphics.centeredText(this.font, this.title, cx, top + 7, 0xFFDCE6F2);
        graphics.text(this.font, Component.translatable("gui.superbia.bomb.x"),
                left + 16, top + 40, 0xFFC6D6E8, false);
        graphics.text(this.font, Component.translatable("gui.superbia.bomb.z"),
                left + 16, top + 66, 0xFFC6D6E8, false);
        if (feedback != null) {
            drawCenteredFitted(graphics, feedback, cx, top + 148, PANEL_W - 16, 0xFFE07A7A);
        } else {
            drawCenteredFitted(graphics, Component.translatable("gui.superbia.bomb.hint"),
                    cx, top + 148, PANEL_W - 16, 0xFF8FA6C0);
        }
    }

    private void drawCenteredFitted(GuiGraphicsExtractor graphics, Component text, int cx, int y, int maxWidth, int color) {
        String raw = text.getString();
        int width = this.font.width(raw);
        if (width <= maxWidth) {
            graphics.centeredText(this.font, raw, cx, y, color);
            return;
        }
        float scale = maxWidth / (float) width;
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) cx, (float) y);
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, raw, -width / 2, 0, color, false);
        graphics.pose().popMatrix();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
