package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.event.FixedMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Draws a tiny corner padlock on locked hotbar/offhand/armour slots without replacing item rendering. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class FixedModeOverlay {
    private static final int[] LOCK_ROWS = {
            0b0110,
            0b1001,
            0b1111,
            0b1111,
            0b1111
    };
    private static final int LOCK_GOLD = 0xFFFFD75E;
    private static final int LOCK_SHADOW = 0xE0302818;

    private FixedModeOverlay() {}

    @SubscribeEvent
    public static void onContainerForeground(ContainerScreenEvent.Render.Foreground event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.player instanceof LocalPlayer player) || !FixedMode.isEnabled(player)) {
            return;
        }
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        GuiGraphics graphics = event.getGuiGraphics();
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory inventory && inventory.player == player
                    && FixedMode.isLockedSlot(player, slot.getContainerSlot())) {
                // Top-right corner: the item icon, stack count, and durability bar stay readable.
                drawLock(graphics, left + slot.x + 12, top + slot.y + 1, true);
            }
        }
    }

    @SubscribeEvent
    public static void onHudPost(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || !(minecraft.player instanceof LocalPlayer player)
                || !FixedMode.isEnabled(player)) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int hotbarX = width / 2 - 88;
        int hotbarY = height - 19;
        for (int slot = 0; slot < 9; slot++) {
            if (FixedMode.isLockedSlot(player, slot)) {
                // The four-pixel gap immediately right of each HUD icon keeps the icon unobstructed.
                drawLock(graphics, hotbarX + slot * 20 + 16, hotbarY + 7, false);
            }
        }
        if (FixedMode.isLockedSlot(player, 40)) {
            boolean offhandOnLeft = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
            int offhandX = offhandOnLeft ? width / 2 - 117 : width / 2 + 101;
            // Place the badge in the gap between the offhand icon and the hotbar, never over either icon.
            drawLock(graphics, offhandOnLeft ? offhandX + 16 : offhandX - 4, hotbarY + 7, false);
        }
    }

    private static void drawLock(GuiGraphics graphics, int x, int y, boolean shadow) {
        for (int row = 0; row < LOCK_ROWS.length; row++) {
            for (int col = 0; col < 4; col++) {
                if ((LOCK_ROWS[row] & (1 << (3 - col))) == 0) {
                    continue;
                }
                if (shadow) {
                    graphics.fill(x + col + 1, y + row + 1, x + col + 2, y + row + 2, LOCK_SHADOW);
                }
                graphics.fill(x + col, y + row, x + col + 1, y + row + 1, LOCK_GOLD);
            }
        }
    }
}
