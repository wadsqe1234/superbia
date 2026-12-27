package com.superbia.storage;

import com.superbia.ModDataComponents;
import com.superbia.api.PortableReaderApi;
import com.superbia.api.PortableReaderHandle;
import com.superbia.api.PortableReaderSource;
import com.superbia.block.BlackholeReaderBlockEntity;
import com.superbia.item.PortableBlackholeReaderItem;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.net.StorageReaderStatePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Server-side binding flow of the two reader forms. The menu records which source opened it
 * (portable item in a hand or a wall reader block entity); binding changes are always written to
 * that source after re-validating the source and the channel permissions.
 *
 * <p>Target-26 adaptation: {@code player.level()} (covariant {@code ServerLevel}) replaces
 * {@code player.serverLevel()}; the portable reader item, wall reader block entity and terminal
 * menu are the target migrated/staged classes. Open, bind, commit, unbind and permission logic is
 * unchanged.</p>
 */
public final class ReaderBindingService {
    private ReaderBindingService() {}

    // ------------------------------------------------------------------ open

    /** Opens the terminal for a portable reader stack held in {@code hand}. */
    public static void openFromMobile(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (player == null || hand == null || !isMobileSource(stack)) {
            return;
        }
        openMobileSource(player, hand, -1, stack);
    }

    /**
     * Hotkey entry: finds a portable reader anywhere in the player's inventory and opens it with
     * the same bound/unbound flow as right-click use. Returns whether a reader was found.
     */
    public static boolean openFromInventory(ServerPlayer player) {
        if (player == null || player.isRemoved()) {
            return false;
        }
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (isMobileSource(stack)) {
                openMobileSource(player, null, slot, stack);
                return true;
            }
        }
        return openFromExternal(player);
    }

    /** Queries registered external sources in order; source and handle failures are isolated. */
    private static boolean openFromExternal(ServerPlayer player) {
        for (PortableReaderSource source : PortableReaderApi.sources()) {
            try {
                var found = source.find(player);
                if (found == null || found.isEmpty()) {
                    continue;
                }
                PortableReaderHandle handle = found.get();
                if (handle == null || !handle.valid(player)) {
                    continue;
                }
                ItemStack current = handle.stack();
                if (!isMobileSource(current)) {
                    continue;
                }
                openMobileHandle(player, handle, current.copy());
                return true;
            } catch (RuntimeException | LinkageError ignored) {
                // A failing optional source is treated as empty; other sources and the main
                // inventory remain unaffected.
            }
        }
        return false;
    }

    private static boolean safeCommit(PortableReaderHandle handle, ServerPlayer player, ItemStack stack) {
        try {
            return handle.commit(player, stack);
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static void openMobileHandle(ServerPlayer player, PortableReaderHandle handle, ItemStack working) {
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.onLogin(player);
        closeOpenTerminal(player);
        UUID bound = working.get(ModDataComponents.READER_CHANNEL.get());
        if (bound == null) {
            openExternalMenu(player, handle, null, true);
            return;
        }
        ChannelRecord channel = manager.data().findChannel(bound);
        if (channel == null || !canBind(channel, player)) {
            clearMobileComponents(working);
            safeCommit(handle, player, working);
            manager.sendFeedback(player, channel == null ? StorageFeedback.CHANNEL_NOT_FOUND : StorageFeedback.NO_ACCESS);
            openExternalMenu(player, handle, null, true);
            return;
        }
        if (!channel.name.equals(working.get(ModDataComponents.READER_CHANNEL_NAME.get()))) {
            working.set(ModDataComponents.READER_CHANNEL_NAME.get(), channel.name);
            safeCommit(handle, player, working);
        }
        manager.sync().subscribe(player, bound);
        manager.sendTo(player, new StorageReaderStatePayload(bound, channel.name));
        openExternalMenu(player, handle, bound, false);
    }

    private static void openMobileSource(ServerPlayer player, @Nullable InteractionHand hand, int inventorySlot,
                                         ItemStack stack) {
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.onLogin(player);
        closeOpenTerminal(player);
        UUID bound = stack.get(ModDataComponents.READER_CHANNEL.get());
        if (bound == null) {
            openMobileMenu(player, hand, inventorySlot, null, true);
            return;
        }
        ChannelRecord channel = manager.data().findChannel(bound);
        if (channel == null || !canBind(channel, player)) {
            clearMobileComponents(stack);
            player.getInventory().setChanged();
            manager.sendFeedback(player, channel == null ? StorageFeedback.CHANNEL_NOT_FOUND : StorageFeedback.NO_ACCESS);
            openMobileMenu(player, hand, inventorySlot, null, true);
            return;
        }
        if (!channel.name.equals(stack.get(ModDataComponents.READER_CHANNEL_NAME.get()))) {
            stack.set(ModDataComponents.READER_CHANNEL_NAME.get(), channel.name);
            player.getInventory().setChanged();
        }
        // Prime the client subscription before the menu screen exists: bound readers open straight
        // onto the storage view instead of briefly showing the channel list while packets arrive.
        manager.sync().subscribe(player, bound);
        manager.sendTo(player, new StorageReaderStatePayload(bound, channel.name));
        openMobileMenu(player, hand, inventorySlot, bound, false);
    }

    /** Opens the terminal for a placed wall reader. */
    public static void openFromBlock(ServerPlayer player, BlackholeReaderBlockEntity reader) {
        if (player == null || reader == null || reader.isRemoved()) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.onLogin(player);
        closeOpenTerminal(player);
        BlockPos pos = reader.getBlockPos();
        UUID bound = reader.boundChannel;
        if (bound == null) {
            openBlockMenu(player, pos, null, true);
            return;
        }
        ChannelRecord channel = manager.data().findChannel(bound);
        if (channel == null || !canBind(channel, player)) {
            reader.clearBinding();
            manager.sendFeedback(player, channel == null ? StorageFeedback.CHANNEL_NOT_FOUND : StorageFeedback.NO_ACCESS);
            openBlockMenu(player, pos, null, true);
            return;
        }
        if (!channel.name.equals(reader.boundChannelName)) {
            reader.setBinding(bound, channel.name);
        }
        // Same ordering as the portable reader: state and header first, then open the screen.
        manager.sync().subscribe(player, bound);
        manager.sendTo(player, new StorageReaderStatePayload(bound, channel.name));
        openBlockMenu(player, pos, bound, false);
    }

    private static void openMobileMenu(ServerPlayer player, @Nullable InteractionHand hand, int inventorySlot,
                                       @Nullable UUID boundChannel, boolean pending) {
        player.openMenu(new SimpleMenuProvider((windowId, inventory, p) -> {
            StorageTerminalMenu menu = new StorageTerminalMenu(windowId, inventory);
            menu.readerHand = hand;
            menu.readerInventorySlot = inventorySlot;
            menu.readerPos = null;
            menu.readerBindingPending = pending;
            menu.readerBoundChannel = boundChannel;
            return menu;
        }, Component.translatable("gui.superbia.storage.title")));
    }

    private static void openBlockMenu(ServerPlayer player, BlockPos pos, @Nullable UUID boundChannel, boolean pending) {
        player.openMenu(new SimpleMenuProvider((windowId, inventory, p) -> {
            StorageTerminalMenu menu = new StorageTerminalMenu(windowId, inventory);
            menu.readerHand = null;
            menu.readerPos = pos;
            menu.readerBindingPending = pending;
            menu.readerBoundChannel = boundChannel;
            return menu;
        }, Component.translatable("gui.superbia.storage.title")));
    }

    private static void openExternalMenu(ServerPlayer player, PortableReaderHandle handle,
                                         @Nullable UUID boundChannel, boolean pending) {
        player.openMenu(new SimpleMenuProvider((windowId, inventory, p) -> {
            StorageTerminalMenu menu = new StorageTerminalMenu(windowId, inventory);
            menu.readerExternalHandle = handle;
            menu.readerBindingPending = pending;
            menu.readerBoundChannel = boundChannel;
            return menu;
        }, Component.translatable("gui.superbia.storage.title")));
    }

    /**
     * Closes a still-open terminal/reader menu before a new reader menu primes its subscription.
     * Otherwise {@code ServerPlayer.openMenu} would invoke the old menu's {@code removed} hook
     * after the fresh subscription was created, and the unconditional terminal-close cleanup would
     * immediately unsubscribe the newly opened bound reader.
     */
    private static void closeOpenTerminal(ServerPlayer player) {
        if (player.containerMenu instanceof StorageTerminalMenu) {
            player.doCloseContainer();
        }
    }

    // ------------------------------------------------------------------ bind while pending

    /**
     * Called for every subscribe request of a terminal menu. A pending reader menu binds its source
     * to the requested channel when the source is still valid and the player may access the channel;
     * otherwise the menu stays pending. Regular terminal menus are never affected.
     */
    public static void tryBindPendingOnSubscribe(ServerPlayer player, StorageTerminalMenu menu, UUID channelId) {
        if (player == null || menu == null || channelId == null || !menu.readerBindingPending) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = manager.data().findChannel(channelId);
        if (channel == null || !canBind(channel, player)) {
            return;
        }
        if (!bindSource(player, menu, channelId, channel.name)) {
            return;
        }
        menu.readerBindingPending = false;
        menu.readerBoundChannel = channelId;
        manager.sendTo(player, new StorageReaderStatePayload(channelId, channel.name));
    }

    /** Writes the binding to the menu's current source; returns {@code false} when the source is gone. */
    private static boolean bindSource(ServerPlayer player, StorageTerminalMenu menu, UUID channelId, String channelName) {
        if (menu.readerHand != null) {
            ItemStack held = player.getItemInHand(menu.readerHand);
            if (!isMobileSource(held)) {
                return false;
            }
            held.set(ModDataComponents.READER_CHANNEL.get(), channelId);
            held.set(ModDataComponents.READER_CHANNEL_NAME.get(), channelName);
            player.getInventory().setChanged();
            return true;
        }
        if (menu.readerInventorySlot >= 0) {
            ItemStack carried = player.getInventory().getItem(menu.readerInventorySlot);
            if (!isMobileSource(carried)) {
                return false;
            }
            carried.set(ModDataComponents.READER_CHANNEL.get(), channelId);
            carried.set(ModDataComponents.READER_CHANNEL_NAME.get(), channelName);
            player.getInventory().setChanged();
            return true;
        }
        if (menu.readerExternalHandle != null) {
            PortableReaderHandle handle = menu.readerExternalHandle;
            try {
                if (!handle.valid(player)) {
                    return false;
                }
                ItemStack current = handle.stack();
                if (!isMobileSource(current)) {
                    return false;
                }
                ItemStack updated = current.copy();
                updated.set(ModDataComponents.READER_CHANNEL.get(), channelId);
                updated.set(ModDataComponents.READER_CHANNEL_NAME.get(), channelName);
                return safeCommit(handle, player, updated);
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }
        if (menu.readerPos != null) {
            BlackholeReaderBlockEntity reader = readerAt(player, menu.readerPos);
            if (reader == null) {
                return false;
            }
            reader.setBinding(channelId, channelName);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ unbind

    /** Removes the current binding of the menu's reader source and returns the menu to channel choice. */
    public static void unbind(ServerPlayer player, StorageTerminalMenu menu) {
        if (player == null || menu == null || !menu.hasReaderSource()) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        boolean sourceValid = false;
        boolean sourceHadBinding = false;
        if (menu.readerHand != null) {
            ItemStack held = player.getItemInHand(menu.readerHand);
            if (isMobileSource(held)) {
                sourceValid = true;
                sourceHadBinding = held.has(ModDataComponents.READER_CHANNEL.get())
                        || held.has(ModDataComponents.READER_CHANNEL_NAME.get());
                if (sourceHadBinding) {
                    clearMobileComponents(held);
                    player.getInventory().setChanged();
                }
            }
        } else if (menu.readerInventorySlot >= 0) {
            ItemStack carried = player.getInventory().getItem(menu.readerInventorySlot);
            if (isMobileSource(carried)) {
                sourceValid = true;
                sourceHadBinding = carried.has(ModDataComponents.READER_CHANNEL.get())
                        || carried.has(ModDataComponents.READER_CHANNEL_NAME.get());
                if (sourceHadBinding) {
                    clearMobileComponents(carried);
                    player.getInventory().setChanged();
                }
            }
        } else if (menu.readerExternalHandle != null) {
            PortableReaderHandle handle = menu.readerExternalHandle;
            try {
                if (handle.valid(player)) {
                    ItemStack current = handle.stack();
                    if (isMobileSource(current)) {
                        sourceValid = true;
                        sourceHadBinding = current.has(ModDataComponents.READER_CHANNEL.get())
                                || current.has(ModDataComponents.READER_CHANNEL_NAME.get());
                        if (sourceHadBinding) {
                            ItemStack updated = current.copy();
                            clearMobileComponents(updated);
                            if (!safeCommit(handle, player, updated)) {
                                sourceValid = false;
                            }
                        }
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
                sourceValid = false;
            }
        } else {
            BlackholeReaderBlockEntity reader = readerAt(player, menu.readerPos);
            if (reader != null) {
                sourceValid = true;
                sourceHadBinding = reader.boundChannel != null || reader.boundChannelName != null;
                if (sourceHadBinding) {
                    reader.clearBinding();
                }
            }
        }
        if (menu.readerBoundChannel == null && !sourceHadBinding) {
            return;
        }
        manager.sync().unsubscribe(player);
        menu.readerBindingPending = true;
        menu.readerBoundChannel = null;
        manager.sendTo(player, new StorageReaderStatePayload(null, ""));
        if (!sourceValid) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static boolean canBind(ChannelRecord channel, ServerPlayer player) {
        return StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, player.getUUID());
    }

    private static boolean isMobileSource(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof PortableBlackholeReaderItem;
    }

    private static void clearMobileComponents(ItemStack stack) {
        stack.remove(ModDataComponents.READER_CHANNEL.get());
        stack.remove(ModDataComponents.READER_CHANNEL_NAME.get());
    }

    @Nullable
    private static BlackholeReaderBlockEntity readerAt(ServerPlayer player, @Nullable BlockPos pos) {
        if (pos == null) {
            return null;
        }
        ServerLevel level = player.level();
        if (!level.isLoaded(pos)) {
            return null;
        }
        return level.getBlockEntity(pos) instanceof BlackholeReaderBlockEntity reader ? reader : null;
    }
}
