package com.superbia.menu;

import com.superbia.api.PortableReaderHandle;
import com.superbia.storage.StorageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Storage terminal menu: only the player's 36 inventory slots (27 main + 9 hotbar) so the vanilla
 * carried-item ("cursor") mechanics stay authoritative. The storage rows themselves are drawn and
 * clicked by {@code StorageTerminalScreen}; deposits/extractions arrive as C2S payloads.
 *
 * <p>Target-26 adaptation: the menu type is the staged, unregistered
 * {@link StorageTerminalRegistrations#STORAGE_TERMINAL} holder and {@link ServerPlayer#level()}
 * (covariant {@code ServerLevel}) replaces the old {@code serverLevel()}. Layout constants,
 * reader context, slot layout, quick-move, validity and removal cleanup are unchanged.</p>
 */
public class StorageTerminalMenu extends AbstractContainerMenu {
    public static final int MAIN_SLOTS = 27;
    public static final int HOTBAR_SLOTS = 9;
    public static final int TOTAL_SLOTS = MAIN_SLOTS + HOTBAR_SLOTS;

    /** Slot coordinates relative to the 360×236 screen (see PLAN §5.2). */
    public static final int MAIN_X = 99;
    public static final int MAIN_Y = 142;
    public static final int HOTBAR_X = 99;
    public static final int HOTBAR_Y = 200;

    private final Inventory inventory;

    // Reader context (server side only; the client instance keeps the defaults).
    @Nullable
    public InteractionHand readerHand;
    /** Raw player-inventory index when opened by the portable-reader hotkey; -1 otherwise. */
    public int readerInventorySlot = -1;
    /** Server-side handle for a reader supplied by a registered external source. */
    @Nullable
    public PortableReaderHandle readerExternalHandle;
    @Nullable
    public BlockPos readerPos;
    public boolean readerBindingPending;
    @Nullable
    public UUID readerBoundChannel;

    /** Both sides use this constructor through the {@code MenuType} factory. */
    public StorageTerminalMenu(int windowId, Inventory inventory) {
        super(StorageTerminalRegistrations.STORAGE_TERMINAL.get(), windowId);
        this.inventory = inventory;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, MAIN_X + col * 18, MAIN_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, HOTBAR_X + col * 18, HOTBAR_Y));
        }
    }

    /**
     * Moves the 36 player slots to new client-side coordinates. Existing slot positions in the
     * synchronizer's parallel arrays are kept (no slots are added or removed): the slot order
     * (27 main followed by 9 hotbar) and backing inventory indices stay identical to the server
     * menu, so only the screen drawing/hit positions change.
     */
    public void layoutPlayerSlots(int mainX, int mainY, int hotbarY) {
        if (this.slots.size() != TOTAL_SLOTS) {
            return;
        }
        int menuIndex = 0;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                Slot replacement = new Slot(this.inventory, col + row * 9 + 9, mainX + col * 18, mainY + row * 18);
                replacement.index = menuIndex;
                this.slots.set(menuIndex, replacement);
                menuIndex++;
            }
        }
        for (int col = 0; col < 9; col++) {
            Slot replacement = new Slot(this.inventory, col, mainX + col * 18, hotbarY);
            replacement.index = menuIndex;
            this.slots.set(menuIndex, replacement);
            menuIndex++;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // First version: no shift quick-move between the player inventory and storage.
        return ItemStack.EMPTY;
    }

    /** Whether this menu was opened by a portable or wall reader. */
    public boolean hasReaderSource() {
        return this.readerHand != null || this.readerInventorySlot >= 0 || this.readerPos != null
                || this.readerExternalHandle != null;
    }

    @Override
    public void removed(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            StorageManager manager = StorageManager.getIfPresent(serverPlayer.level().getServer());
            if (manager != null) {
                manager.onTerminalMenuClosed(serverPlayer, this);
            }
        }
        super.removed(player);
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
