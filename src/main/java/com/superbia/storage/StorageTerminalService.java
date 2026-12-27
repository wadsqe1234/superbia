package com.superbia.storage;

import com.superbia.ModItems;
import com.superbia.item.PrideTerminalItem;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.WhitelistEntry;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Util;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Storage terminal service: opening the terminal menu, channel list, subscription delegation and
 * owner management operations. Every C2S entry re-validates that the player still has a
 * {@link StorageTerminalMenu} open (and re-checks channel permissions) instead of trusting the client.
 *
 * <p>Cursor deposits and extractions ({@link #handleDeposit}, {@link #handleExtract}) are authoritative
 * server transactions: the ledger is changed first, then the menu cursor is updated and broadcast, and
 * any rejection leaves both the ledger and the cursor untouched.</p>
 *
 * <p>Target-26 adaptation: players resolve their server level through the covariant
 * {@code player.level()}; the whitelist name lookup uses the target
 * {@code server.services().nameToIdCache()} ({@code UserNameToIdResolver}, the replacement for
 * the removed {@code GameProfileCache}), still on {@code Util.backgroundExecutor()} with the
 * result applied back on the server thread and all checks repeated; inventory slot access uses
 * {@code Inventory.getNonEquipmentItems()} because the backing list is private on target. All
 * entry points, permission checks, cursor transactions and feedback codes are unchanged.</p>
 */
public final class StorageTerminalService {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-storage");

    public static final int MAX_EXTRACT_AMOUNT = 4096;

    private StorageTerminalService() {}

    // ------------------------------------------------------------------ open

    /** Entry for {@code StorageOpenRequestPayload}. */
    public static void handleOpenRequest(ServerPlayer player) {
        openTerminal(player);
    }

    /** Opens the storage terminal menu if the player carries the Pride Terminal item. */
    public static void openTerminal(ServerPlayer player) {
        if (!hasTerminal(player)) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.onLogin(player);
        player.openMenu(new SimpleMenuProvider(
                (windowId, inventory, p) -> new StorageTerminalMenu(windowId, inventory),
                Component.translatable("gui.superbia.storage.title")));
    }

    public static boolean hasTerminal(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof PrideTerminalItem) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static StorageTerminalMenu requireTerminalMenu(ServerPlayer player) {
        return player.containerMenu instanceof StorageTerminalMenu menu ? menu : null;
    }

    // ------------------------------------------------------------------ channel list

    public static void handleChannelListRequest(ServerPlayer player, int requestId) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        sendChannelList(player, requestId);
    }

    public static void sendChannelList(ServerPlayer player, int requestId) {
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        UUID viewer = player.getUUID();
        List<ChannelSummary> rows = new ArrayList<>();
        for (ChannelRecord channel : data.channels.values()) {
            if (StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, viewer)) {
                rows.add(summarize(manager, channel, viewer));
            }
        }
        rows.sort(Comparator.comparing((ChannelSummary s) -> !s.canManage())
                .thenComparing(ChannelSummary::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.id().toString()));
        if (rows.size() > StorageLimits.MAX_CHANNEL_LIST_ENTRIES) {
            LOGGER.warn("[superbia/storage] player {} can access {} channels; truncating list to {}",
                    viewer, rows.size(), StorageLimits.MAX_CHANNEL_LIST_ENTRIES);
            rows = new ArrayList<>(rows.subList(0, StorageLimits.MAX_CHANNEL_LIST_ENTRIES));
        }
        manager.sendTo(player, new StorageChannelListPayload(requestId, rows));
    }

    private static ChannelSummary summarize(StorageManager manager, ChannelRecord channel, UUID viewerId) {
        return new ChannelSummary(
                channel.id,
                channel.name,
                channel.owner,
                manager.resolveName(channel.owner),
                channel.isPublic(),
                StorageRules.canManage(channel.owner, viewerId),
                channel.boundArray != null,
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity(),
                channel.ledger.typeCount(),
                channel.ledger.totalCount());
    }

    // ------------------------------------------------------------------ subscription

    public static void handleSubscribe(ServerPlayer player, UUID channelId) {
        StorageTerminalMenu menu = requireTerminalMenu(player);
        if (menu == null) {
            return;
        }
        // A reader waiting for a channel binds to the requested channel when allowed; other menus are untouched.
        ReaderBindingService.tryBindPendingOnSubscribe(player, menu, channelId);
        StorageManager manager = StorageManager.get(player.level().getServer());
        if (menu.hasReaderSource() && !menu.readerBindingPending && menu.readerBoundChannel != null
                && !menu.readerBoundChannel.equals(channelId)) {
            // A bound reader stays on its channel until it is unbound; it cannot switch to another one.
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        manager.sync().subscribe(player, channelId);
    }

    public static void handleUnsubscribe(ServerPlayer player, UUID channelId) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager.get(player.level().getServer()).sync().unsubscribe(player, channelId);
    }

    // ------------------------------------------------------------------ cursor deposit / extract

    /**
     * Resolves the target channel of a cursor transaction and checks that the request really comes from
     * the player's current subscription. On failure the matching feedback is sent and {@code null} is
     * returned; nothing else is modified.
     */
    @Nullable
    private static ChannelRecord authorizeCursorChannel(StorageManager manager, ServerPlayer player, UUID channelId) {
        ChannelRecord channel = channelId == null ? null : manager.data().findChannel(channelId);
        StorageFeedback error;
        if (channelId == null) {
            error = StorageFeedback.INVALID_REQUEST;
        } else if (channel == null) {
            error = StorageFeedback.CHANNEL_NOT_FOUND;
        } else if (!StorageRules.canAccess(channel.mode, channel.owner, channel.whitelist, player.getUUID())) {
            error = StorageFeedback.NO_ACCESS;
        } else if (!manager.sync().isSubscribed(player.getUUID(), channelId)) {
            // The client may only act on the channel it is currently subscribed to on the server.
            error = StorageFeedback.INVALID_REQUEST;
        } else {
            return channel;
        }
        manager.sendFeedback(player, error);
        return null;
    }

    /**
     * Deposits the cursor stack (or a single item when {@code single}) into the channel.
     *
     * <p>The ledger insert is simulated first, so a new type is only interned when the channel can
     * actually take it. On success the accepted amount is removed from the cursor (what does not fit
     * stays on the cursor) and the cursor is broadcast to the client.</p>
     */
    public static void handleDeposit(ServerPlayer player, UUID channelId, boolean single) {
        StorageTerminalMenu menu = requireTerminalMenu(player);
        if (menu == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = authorizeCursorChannel(manager, player, channelId);
        if (channel == null) {
            return;
        }
        ItemStack carried = menu.getCarried();
        if (carried == null || carried.isEmpty()) {
            manager.sendFeedback(player, StorageFeedback.NOTHING_HELD);
            return;
        }
        if (carried.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
            manager.sendFeedback(player, StorageFeedback.NOT_STORABLE);
            return;
        }
        int held = carried.getCount();
        long amount = single ? 1L : (long) held;
        if (held <= 0 || amount <= 0L) {
            manager.sendFeedback(player, StorageFeedback.NOTHING_HELD);
            return;
        }
        ChannelLedger ledger = channel.ledger;
        ItemStack canonical = carried.copyWithCount(1);
        int existing = data.types.find(canonical);
        boolean isNewType = existing < 0;
        int typeId;
        if (isNewType) {
            if (ledger.totalCount() >= Long.MAX_VALUE) {
                manager.sendFeedback(player, StorageFeedback.CHANNEL_FULL);
                return;
            }
            if (!ledger.hasFreeTypeSlotOnSomeDrive()) {
                manager.sendFeedback(player, StorageFeedback.TYPES_FULL);
                return;
            }
            // The id intern() is about to assign. Simulating with it first keeps the global type table
            // untouched when the ledger turns out not to accept the stack.
            typeId = data.types.size();
        } else {
            typeId = existing;
        }
        long accepted = ledger.insert(typeId, amount, true);
        if (accepted <= 0L) {
            StorageFeedback error;
            if (ledger.totalCount() >= Long.MAX_VALUE) {
                error = StorageFeedback.CHANNEL_FULL;
            } else if (isNewType && !ledger.hasFreeTypeSlotOnSomeDrive()) {
                error = StorageFeedback.TYPES_FULL;
            } else {
                error = StorageFeedback.INVALID_REQUEST;
            }
            manager.sendFeedback(player, error);
            return;
        }
        if (isNewType) {
            int interned = data.types.intern(canonical);
            if (interned != typeId) {
                LOGGER.error("[superbia/storage] type table assigned id {} instead of predicted {} for channel {}",
                        interned, typeId, channelId);
                data.markDirty();
                manager.sendFeedback(player, StorageFeedback.INTERNAL_ERROR);
                return;
            }
            data.markDirty();
        }
        long executed = ledger.insert(typeId, accepted, false);
        if (executed != accepted) {
            // Should not happen on the single server thread; never let the ledger and the cursor diverge.
            LOGGER.error("[superbia/storage] deposit into channel {} type {} predicted {} but applied {}; rolling back",
                    channelId, typeId, accepted, executed);
            if (executed > 0L) {
                ledger.extract(typeId, executed, false);
            }
            data.markDirty();
            manager.sendFeedback(player, StorageFeedback.INTERNAL_ERROR);
            return;
        }
        ItemStack remaining = carried.copy();
        remaining.shrink((int) accepted);
        menu.setCarried(remaining.isEmpty() ? ItemStack.EMPTY : remaining);
        IntLongMap changed = new IntLongMap();
        changed.put(typeId, 1L);
        manager.afterContentMutation(channel, changed);
        menu.broadcastChanges();
        manager.sendFeedback(player, StorageFeedback.OK);
    }

    /**
     * Extracts up to {@code amount} items of {@code typeId} onto the cursor. Only as many items as the
     * cursor can take (and the channel holds) are moved; the ledger is debited by exactly the amount
     * placed on the cursor.
     */
    public static void handleExtract(ServerPlayer player, UUID channelId, int typeId, int amount) {
        StorageTerminalMenu menu = requireTerminalMenu(player);
        if (menu == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = authorizeCursorChannel(manager, player, channelId);
        if (channel == null) {
            return;
        }
        if (amount <= 0 || amount > MAX_EXTRACT_AMOUNT || typeId < 0) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ItemStack descriptor = data.types.descriptor(typeId);
        if (descriptor.isEmpty()) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ChannelLedger ledger = channel.ledger;
        long have = ledger.getCount(typeId);
        if (have <= 0L) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ItemStack carried = menu.getCarried();
        boolean cursorEmpty = carried == null || carried.isEmpty();
        int room;
        if (cursorEmpty) {
            room = descriptor.getMaxStackSize();
        } else {
            if (!ItemStack.isSameItemSameComponents(carried, descriptor)) {
                manager.sendFeedback(player, StorageFeedback.CURSOR_BLOCKED);
                return;
            }
            int maxStack = carried.getMaxStackSize();
            if (carried.getCount() >= maxStack) {
                manager.sendFeedback(player, StorageFeedback.CURSOR_BLOCKED);
                return;
            }
            room = maxStack - carried.getCount();
        }
        if (room <= 0) {
            manager.sendFeedback(player, StorageFeedback.CURSOR_BLOCKED);
            return;
        }
        int desired = (int) Math.min((long) amount, Math.min(have, (long) room));
        if (desired <= 0) {
            manager.sendFeedback(player, StorageFeedback.CURSOR_BLOCKED);
            return;
        }
        long predicted = ledger.extract(typeId, desired, true);
        if (predicted <= 0L) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        if (predicted != desired) {
            LOGGER.warn("[superbia/storage] extract from channel {} type {} predicted {} instead of {}",
                    channelId, typeId, predicted, desired);
        }
        long taken = ledger.extract(typeId, predicted, false);
        if (taken <= 0L) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        if (taken != predicted) {
            // The ledger only gave back `taken`; credit exactly that amount so nothing is lost.
            LOGGER.warn("[superbia/storage] extract from channel {} type {} removed {} instead of predicted {}",
                    channelId, typeId, taken, predicted);
        }
        ItemStack updated;
        if (cursorEmpty) {
            updated = descriptor.copyWithCount((int) taken);
        } else {
            updated = carried.copy();
            updated.grow((int) taken);
        }
        menu.setCarried(updated);
        IntLongMap changed = new IntLongMap();
        changed.put(typeId, 1L);
        manager.afterContentMutation(channel, changed);
        menu.broadcastChanges();
        manager.sendFeedback(player, StorageFeedback.OK);
    }

    /**
     * Shift+left-click on a stored type: moves one full stack directly from the channel into the
     * player's inventory without touching the cursor. Fails atomically when the inventory cannot
     * hold the whole requested stack.
     */
    public static void handleQuickWithdraw(ServerPlayer player, UUID channelId, int typeId) {
        StorageTerminalMenu menu = requireTerminalMenu(player);
        if (menu == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = authorizeCursorChannel(manager, player, channelId);
        if (channel == null) {
            return;
        }
        if (typeId < 0) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ItemStack descriptor = data.types.descriptor(typeId);
        if (descriptor.isEmpty()) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ChannelLedger ledger = channel.ledger;
        long have = ledger.getCount(typeId);
        if (have <= 0L) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        int maxStack = descriptor.getMaxStackSize();
        int want = (int) Math.min((long) maxStack, have);
        if (want <= 0) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        Inventory inventory = player.getInventory();
        // Target-26 Inventory keeps its 36 backing slots private and exposes them only through
        // getNonEquipmentItems(); this view is the same live list the old code iterated.
        NonNullList<ItemStack> items = inventory.getNonEquipmentItems();
        int space = 0;
        for (ItemStack existing : items) {
            if (existing.isEmpty()) {
                space += maxStack;
            } else if (ItemStack.isSameItemSameComponents(existing, descriptor)) {
                space += Math.max(0, existing.getMaxStackSize() - existing.getCount());
            }
        }
        if (space < want) {
            manager.sendFeedback(player, StorageFeedback.INVENTORY_FULL);
            return;
        }
        ItemStack[] snapshot = new ItemStack[items.size()];
        for (int i = 0; i < snapshot.length; i++) {
            snapshot[i] = items.get(i).copy();
        }
        long taken = ledger.extract(typeId, want, false);
        if (taken <= 0L) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ItemStack toAdd = descriptor.copyWithCount((int) taken);
        boolean added = inventory.add(toAdd);
        if (!added || !toAdd.isEmpty()) {
            // Capacity was checked above; restore the snapshot so nothing can be duplicated or lost.
            for (int i = 0; i < snapshot.length; i++) {
                items.set(i, snapshot[i]);
            }
            inventory.setChanged();
            long restored = ledger.insert(typeId, taken, false);
            LOGGER.error("[superbia/storage] direct withdraw into inventory failed for channel {} type {} ({} of {} taken, restored {})",
                    channelId, typeId, taken - toAdd.getCount(), taken, restored);
            data.markDirty();
            manager.sendFeedback(player, StorageFeedback.INTERNAL_ERROR);
            return;
        }
        inventory.setChanged();
        IntLongMap changed = new IntLongMap();
        changed.put(typeId, 1L);
        manager.afterContentMutation(channel, changed);
        menu.broadcastChanges();
        manager.sendFeedback(player, StorageFeedback.OK);
    }

    /**
     * Shift+left-click on a player inventory slot: deposits that slot's stack directly into the
     * channel without touching the cursor. If only part fits, the remainder stays in the slot.
     */
    public static void handleQuickDeposit(ServerPlayer player, UUID channelId, int inventorySlot) {
        StorageTerminalMenu menu = requireTerminalMenu(player);
        if (menu == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = authorizeCursorChannel(manager, player, channelId);
        if (channel == null) {
            return;
        }
        Inventory inventory = player.getInventory();
        NonNullList<ItemStack> items = inventory.getNonEquipmentItems();
        if (inventorySlot < 0 || inventorySlot >= items.size()) {
            manager.sendFeedback(player, StorageFeedback.INVALID_REQUEST);
            return;
        }
        ItemStack source = inventory.getItem(inventorySlot);
        if (source.isEmpty()) {
            manager.sendFeedback(player, StorageFeedback.NOTHING_HELD);
            return;
        }
        if (source.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
            manager.sendFeedback(player, StorageFeedback.NOT_STORABLE);
            return;
        }
        int held = source.getCount();
        if (held <= 0) {
            manager.sendFeedback(player, StorageFeedback.NOTHING_HELD);
            return;
        }
        ChannelLedger ledger = channel.ledger;
        ItemStack canonical = source.copyWithCount(1);
        int existing = data.types.find(canonical);
        boolean isNewType = existing < 0;
        int typeId;
        if (isNewType) {
            if (ledger.totalCount() >= Long.MAX_VALUE) {
                manager.sendFeedback(player, StorageFeedback.CHANNEL_FULL);
                return;
            }
            if (!ledger.hasFreeTypeSlotOnSomeDrive()) {
                manager.sendFeedback(player, StorageFeedback.TYPES_FULL);
                return;
            }
            typeId = data.types.size();
        } else {
            typeId = existing;
        }
        long accepted = ledger.insert(typeId, (long) held, true);
        if (accepted <= 0L) {
            StorageFeedback error;
            if (ledger.totalCount() >= Long.MAX_VALUE) {
                error = StorageFeedback.CHANNEL_FULL;
            } else if (isNewType && !ledger.hasFreeTypeSlotOnSomeDrive()) {
                error = StorageFeedback.TYPES_FULL;
            } else {
                error = StorageFeedback.INVALID_REQUEST;
            }
            manager.sendFeedback(player, error);
            return;
        }
        if (isNewType) {
            int interned = data.types.intern(canonical);
            if (interned != typeId) {
                LOGGER.error("[superbia/storage] type table assigned id {} instead of predicted {} for channel {}",
                        interned, typeId, channelId);
                data.markDirty();
                manager.sendFeedback(player, StorageFeedback.INTERNAL_ERROR);
                return;
            }
            data.markDirty();
        }
        long executed = ledger.insert(typeId, accepted, false);
        if (executed != accepted) {
            LOGGER.error("[superbia/storage] direct deposit into channel {} type {} predicted {} but applied {}; rolling back",
                    channelId, typeId, accepted, executed);
            if (executed > 0L) {
                ledger.extract(typeId, executed, false);
            }
            data.markDirty();
            manager.sendFeedback(player, StorageFeedback.INTERNAL_ERROR);
            return;
        }
        source.shrink((int) accepted);
        if (source.isEmpty()) {
            inventory.setItem(inventorySlot, ItemStack.EMPTY);
        }
        inventory.setChanged();
        IntLongMap changed = new IntLongMap();
        changed.put(typeId, 1L);
        manager.afterContentMutation(channel, changed);
        menu.broadcastChanges();
        manager.sendFeedback(player, StorageFeedback.OK);
    }

    // ------------------------------------------------------------------ owner management

    /**
     * Owner asks for fresh metadata + whitelist to manage a channel directly from the channel list
     * (without subscribing to / entering its storage view).
     */
    public static void handleManageInfoRequest(ServerPlayer player, UUID channelId) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = channelId == null ? null : manager.data().findChannel(channelId);
        if (channel == null) {
            manager.sendFeedback(player, StorageFeedback.CHANNEL_NOT_FOUND);
            return;
        }
        if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            manager.sendFeedback(player, StorageFeedback.NOT_OWNER);
            return;
        }
        sendManageInfo(manager, player, channel);
    }

    /** Sends current metadata and whitelist to the owner, whether or not they are subscribed. */
    private static void sendManageInfo(StorageManager manager, ServerPlayer player, ChannelRecord channel) {
        manager.sendTo(player, new StorageChannelMetaPayload(
                channel.id,
                channel.name,
                manager.resolveName(channel.owner),
                channel.isPublic(),
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity()));
        sendWhitelist(manager, player, channel);
    }

    public static void handleRename(ServerPlayer player, UUID channelId, String rawName) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = manager.data().findChannel(channelId);
        StorageFeedback result;
        if (channel == null) {
            result = StorageFeedback.CHANNEL_NOT_FOUND;
        } else if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            result = StorageFeedback.NOT_OWNER;
        } else {
            String name = StorageRules.sanitizeChannelName(rawName);
            if (name == null) {
                result = StorageFeedback.NAME_INVALID;
            } else {
                channel.name = name;
                channel.metaRevision++;
                manager.onChannelMetaChanged(channel);
                sendManageInfo(manager, player, channel);
                result = StorageFeedback.OK;
            }
        }
        manager.sendFeedback(player, result);
    }

    public static void handleSetAccessMode(ServerPlayer player, UUID channelId, boolean publicAccess) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = manager.data().findChannel(channelId);
        StorageFeedback result;
        if (channel == null) {
            result = StorageFeedback.CHANNEL_NOT_FOUND;
        } else if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            result = StorageFeedback.NOT_OWNER;
        } else {
            AccessMode target = publicAccess ? AccessMode.PUBLIC : AccessMode.PRIVATE;
            if (channel.mode != target) {
                channel.mode = target;
                channel.metaRevision++;
                // Whitelist entries are kept as-is; subscribers without access any more are revoked.
                manager.onAccessRulesChanged(channel);
            }
            sendManageInfo(manager, player, channel);
            result = StorageFeedback.OK;
        }
        manager.sendFeedback(player, result);
    }

    public static void handleWhitelistAdd(ServerPlayer player, UUID channelId, String playerName) {
        requestWhitelistAdd(player, channelId, playerName);
    }

    /**
     * Adds a whitelisted player by name. Online players are resolved immediately; otherwise the
     * profile cache lookup runs on the background executor and the result is applied back on the
     * server main thread with all checks repeated.
     */
    public static void requestWhitelistAdd(ServerPlayer player, UUID channelId, String rawName) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null) {
            manager.sendFeedback(player, StorageFeedback.CHANNEL_NOT_FOUND);
            return;
        }
        if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            manager.sendFeedback(player, StorageFeedback.NOT_OWNER);
            return;
        }
        if (!StorageRules.isValidPlayerNameInput(rawName)) {
            manager.sendFeedback(player, StorageFeedback.PLAYER_NOT_FOUND);
            return;
        }
        String name = rawName.trim();
        if (channel.whitelist.size() >= StorageLimits.MAX_WHITELIST) {
            manager.sendFeedback(player, StorageFeedback.WHITELIST_FULL);
            return;
        }
        MinecraftServer server = manager.server();
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            finishWhitelistAdd(server, player.getUUID(), channelId,
                    Optional.of(new NameAndId(online.getGameProfile())), null);
            return;
        }
        manager.sendFeedback(player, StorageFeedback.LOOKUP_PENDING);
        // Target-26: GameProfileCache/getProfileCache() are gone. services().nameToIdCache() is the
        // same usercache-backed name -> (UUID, name) lookup that honours resolveOfflineUsers; it
        // still blocks on network/disk, so it runs on the background executor exactly like before.
        CompletableFuture<Optional<NameAndId>> future = CompletableFuture.supplyAsync(
                () -> server.services().nameToIdCache().get(name), Util.backgroundExecutor());
        future.whenComplete((profile, error) -> server.execute(() ->
                finishWhitelistAdd(server, player.getUUID(), channelId, profile, error)));
    }

    private static void finishWhitelistAdd(MinecraftServer server, UUID playerId, UUID channelId,
                                          @Nullable Optional<NameAndId> profile,
                                          @Nullable Throwable error) {
        StorageManager manager = StorageManager.getIfPresent(server);
        if (manager == null) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) {
            return;
        }
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null) {
            manager.sendFeedback(player, StorageFeedback.CHANNEL_NOT_FOUND);
            return;
        }
        if (!StorageRules.canManage(channel.owner, playerId)) {
            manager.sendFeedback(player, StorageFeedback.NOT_OWNER);
            return;
        }
        if (error != null || profile == null || profile.isEmpty()) {
            manager.sendFeedback(player, StorageFeedback.PLAYER_NOT_FOUND);
            return;
        }
        NameAndId resolved = profile.get();
        UUID targetId = resolved.id();
        if (targetId.equals(channel.owner) || targetId.equals(playerId)) {
            manager.sendFeedback(player, StorageFeedback.CANNOT_ADD_SELF);
            return;
        }
        if (channel.whitelist.contains(targetId)) {
            manager.sendFeedback(player, StorageFeedback.ALREADY_WHITELISTED);
            return;
        }
        if (channel.whitelist.size() >= StorageLimits.MAX_WHITELIST) {
            manager.sendFeedback(player, StorageFeedback.WHITELIST_FULL);
            return;
        }
        channel.whitelist.add(targetId);
        data.knownNames.put(targetId, resolved.name());
        channel.metaRevision++;
        data.markDirty();
        sendManageInfo(manager, player, channel);
        manager.sendFeedback(player, StorageFeedback.OK);
    }

    public static void handleWhitelistRemove(ServerPlayer player, UUID channelId, UUID targetUuid) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        ChannelRecord channel = manager.data().findChannel(channelId);
        StorageFeedback result;
        if (channel == null) {
            result = StorageFeedback.CHANNEL_NOT_FOUND;
        } else if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            result = StorageFeedback.NOT_OWNER;
        } else if (targetUuid == null || !channel.whitelist.remove(targetUuid)) {
            result = StorageFeedback.OK;
        } else {
            channel.metaRevision++;
            manager.data().markDirty();
            // Sends the refreshed whitelist to the owner and revokes removed viewers when needed.
            manager.onAccessRulesChanged(channel);
            sendManageInfo(manager, player, channel);
            result = StorageFeedback.OK;
        }
        manager.sendFeedback(player, result);
    }

    public static void handleDeleteChannel(ServerPlayer player, UUID channelId) {
        if (requireTerminalMenu(player) == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = data.findChannel(channelId);
        StorageFeedback result;
        if (channel == null) {
            result = StorageFeedback.CHANNEL_NOT_FOUND;
        } else if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            result = StorageFeedback.NOT_OWNER;
        } else {
            data.channels.remove(channel.id);
            manager.onChannelDeleted(channel);
            result = StorageFeedback.OK;
        }
        manager.sendFeedback(player, result);
    }

    private static void sendWhitelist(StorageManager manager, ServerPlayer player, ChannelRecord channel) {
        List<WhitelistEntry> entries = new ArrayList<>(channel.whitelist.size());
        for (UUID member : channel.whitelist) {
            entries.add(new WhitelistEntry(member, manager.data().knownNames.getOrDefault(member, member.toString())));
        }
        manager.sendTo(player, new StorageWhitelistPayload(channel.id, entries));
    }

    // ------------------------------------------------------------------ lifecycle hooks

    public static void onMenuClosed(ServerPlayer player) {
        // Per-player whitelist lookup state is not stored yet; nothing else to clean up beyond the
        // subscription already dropped by StorageManager.onTerminalMenuClosed.
    }

    public static void onLogout(ServerPlayer player) {
        StorageManager manager = StorageManager.getIfPresent(player.level().getServer());
        if (manager != null) {
            manager.sync().unsubscribe(player);
        }
    }

    public static void onLogin(ServerPlayer player) {
        StorageManager manager = StorageManager.getIfPresent(player.level().getServer());
        if (manager != null) {
            manager.onLogin(player);
        }
    }
}
