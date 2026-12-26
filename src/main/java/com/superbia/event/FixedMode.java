package com.superbia.event;

import com.superbia.ModAttachments;
import com.superbia.tag.ModTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Player-level fixed mode. While enabled, qualifying Superbia tools/armour are locked to the
 * hotbar, offhand or armour slot they currently occupy. The rule is evaluated from live inventory contents,
 * so no per-item flag or slot snapshot is needed. Guard only relocation/removal; durability and
 * component changes of the stack in place remain allowed.
 */
public final class FixedMode {
    private FixedMode() {}

    private static final int HOTBAR_START = 0;
    private static final int HOTBAR_END = 8;
    private static final int ARMOR_START = 36;
    private static final int ARMOR_END = 39;
    private static final int OFFHAND = 40;
    public static final int LIST_NONE = 0;
    public static final int LIST_ITEMS = 1;
    public static final int LIST_ARMOR = 2;
    public static final int LIST_OFFHAND = 3;

    /**
     * Set only while a committed death is executing the vanilla equipment-drop phase. This is a
     * scoped allowance, not a persisted unlock: it ends when the drop call returns.
     */
    private static final ThreadLocal<ServerPlayer> DEATH_DROP_PLAYER = new ThreadLocal<>();

    public static boolean isEnabled(Player player) {
        return player != null && player.getData(ModAttachments.FIXED_MODE.get());
    }

    public static boolean isProtectedItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModTags.ANTI_DISARM);
    }

    private static boolean isProtectedIndex(int inventoryIndex) {
        return (inventoryIndex >= HOTBAR_START && inventoryIndex <= HOTBAR_END)
                || (inventoryIndex >= ARMOR_START && inventoryIndex <= ARMOR_END)
                || inventoryIndex == OFFHAND;
    }

    /** True when this inventory index is a locked hotbar/armour slot for the player. */
    public static boolean isLockedSlot(Player player, int inventoryIndex) {
        return player != null
                && isEnabled(player)
                && isProtectedIndex(inventoryIndex)
                && isProtectedItem(player.getInventory().getItem(inventoryIndex));
    }

    /**
     * True when the exact live stack object is currently held in one of this player's locked slots.
     * Identity avoids affecting separate stacks of the same item elsewhere in the inventory.
     */
    public static boolean isLockedLiveStack(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty() || !isEnabled(player)
                || !isProtectedItem(stack)) {
            return false;
        }
        var inventory = player.getInventory();
        for (int i = HOTBAR_START; i <= HOTBAR_END; i++) {
            if (inventory.getItem(i) == stack) {
                return true;
            }
        }
        for (int i = ARMOR_START; i <= ARMOR_END; i++) {
            if (inventory.getItem(i) == stack) {
                return true;
            }
        }
        return inventory.getItem(OFFHAND) == stack;
    }

    public static boolean hasAnyLockedSlot(Player player) {
        if (!isEnabled(player)) {
            return false;
        }
        for (int i = HOTBAR_START; i <= HOTBAR_END; i++) {
            if (isProtectedItem(player.getInventory().getItem(i))) {
                return true;
            }
        }
        for (int i = ARMOR_START; i <= ARMOR_END; i++) {
            if (isProtectedItem(player.getInventory().getItem(i))) {
                return true;
            }
        }
        return isProtectedItem(player.getInventory().getItem(OFFHAND));
    }

    /**
     * Inventory#setItem / direct equipment write. A locked slot may only be written with its own
     * existing live stack; moving a locked live stack into another slot is also rejected.
     */
    public static boolean blocksReplace(Player player, int inventoryIndex, ItemStack incoming) {
        if (!(player instanceof ServerPlayer) || !isEnabled(player) || isDeathDropAllowed(player)) {
            return false;
        }
        if (isLockedSlot(player, inventoryIndex)) {
            ItemStack old = player.getInventory().getItem(inventoryIndex);
            return incoming != old;
        }
        return isLockedLiveStack(player, incoming);
    }

    /** Inventory#removeItem / removeItemNoUpdate / dropAll of a protected slot. */
    public static boolean blocksRemoval(Player player, int inventoryIndex) {
        if (!(player instanceof ServerPlayer) || isDeathDropAllowed(player)) {
            return false;
        }
        return isLockedSlot(player, inventoryIndex);
    }

    /** Removing a live stack by identity, or adding it to another inventory path. */
    public static boolean blocksLiveStack(Player player, ItemStack stack) {
        return player instanceof ServerPlayer && !isDeathDropAllowed(player)
                && isLockedLiveStack(player, stack);
    }

    public static boolean blocksRawListWrite(ServerPlayer player, int kind, int listIndex, Object incoming) {
        if (!isEnabled(player) || isDeathDropAllowed(player)) {
            return false;
        }
        int combinedIndex = combinedIndex(kind, listIndex);
        if (combinedIndex < 0) {
            return false;
        }
        return !(incoming instanceof ItemStack stack) || blocksReplace(player, combinedIndex, stack);
    }

    public static boolean blocksRawListRemoval(ServerPlayer player, int kind, int listIndex) {
        if (!isEnabled(player) || isDeathDropAllowed(player)) {
            return false;
        }
        int combinedIndex = combinedIndex(kind, listIndex);
        return combinedIndex >= 0 && blocksRemoval(player, combinedIndex);
    }

    public static boolean blocksRawListInsertion(ServerPlayer player, int kind, int listIndex) {
        return isEnabled(player) && !isDeathDropAllowed(player);
    }

    private static int combinedIndex(int kind, int listIndex) {
        return switch (kind) {
            case LIST_ITEMS -> listIndex >= HOTBAR_START && listIndex <= HOTBAR_END ? listIndex : -1;
            case LIST_ARMOR -> listIndex >= 0 && listIndex < ARMOR_END - ARMOR_START + 1
                    ? ARMOR_START + listIndex : -1;
            case LIST_OFFHAND -> listIndex == 0 ? OFFHAND : -1;
            default -> -1;
        };
    }

    public static boolean isDeathDropAllowed(Player player) {
        return player instanceof ServerPlayer && DEATH_DROP_PLAYER.get() == player;
    }

    public static void beginDeathDrop(ServerPlayer player) {
        DEATH_DROP_PLAYER.set(player);
    }

    public static void endDeathDrop(ServerPlayer player) {
        if (DEATH_DROP_PLAYER.get() == player) {
            DEATH_DROP_PLAYER.remove();
        }
    }

    public static void setEnabled(ServerPlayer player, boolean enabled) {
        if (player != null) {
            player.setData(ModAttachments.FIXED_MODE.get(), enabled);
        }
    }

}
