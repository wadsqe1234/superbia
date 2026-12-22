package com.superbia.block;

import com.superbia.ModBlocks;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Block entity of the Black Hole Interface: a 27-slot physical buffer barrel plus the transfer
 * configuration (bound channel, transfer mode, filter mode and canonical filter list).
 *
 * <p>The buffer is a real {@link Container} for {@link BlackholeInterfaceMenu}. The item-handler
 * capability exposes a mode-aware view of the same slots: in insert mode external handlers may only
 * insert items accepted by the filter; in extract mode they may only extract. Internal channel
 * transfers are driven by {@link #serverTick} and touch {@link #items} directly.</p>
 */
public class BlackholeInterfaceBlockEntity extends BlockEntity implements MenuProvider, Container {
    public static final int SCHEMA_VERSION = 1;
    public static final int SLOT_COUNT = 27;
    public static final int MODE_INSERT = 0;
    public static final int MODE_EXTRACT = 1;
    public static final int FILTER_BLACKLIST = 0;
    public static final int FILTER_WHITELIST = 1;
    public static final int FILTER_LIMIT = 27;
    /** Auto-pickup cube half-width: radius 5 means an 11 x 11 x 11 cube around the interface. */
    public static final int MIN_PICKUP_RADIUS = 1;
    public static final int MAX_PICKUP_RADIUS = 5;
    public static final int DEFAULT_PICKUP_RADIUS = MAX_PICKUP_RADIUS;
    public static final int PICKUP_ITEMS_PER_STEP = 64;
    /** Maximum number of items transferred between buffer and channel in one transfer step. */
    public static final int TRANSFER_BUDGET = 64;
    /** Transfer steps run every 4 ticks with a position-based stagger: at most 320 items/second. */
    public static final int TRANSFER_INTERVAL_TICKS = 4;
    public static final int CONTAINER_STACK_LIMIT = 64;

    public final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    public final List<ItemStack> filters = new ArrayList<>();
    /** Tag filters encoded as {@code item:<id>} or {@code block:<id>} (vanilla item or block tags). */
    public final List<String> tagFilters = new ArrayList<>();
    /** Transient EXTRACT cache of filter-matching type ids, reused until filters/channel type set change. */
    public final transient List<Integer> exportTypeCache = new ArrayList<>();
    public transient int exportCursor;
    @Nullable
    public transient UUID exportCacheChannelId;
    public transient long exportCacheGeneration = -1L;
    public transient long exportCacheInfoVersion = -1L;
    @Nullable
    public UUID boundChannel;
    public String boundChannelName = "";
    public int mode = MODE_INSERT;
    public int filterMode = FILTER_BLACKLIST;
    /** Insert-mode only: vacuum matching item drops in the configured cube into the buffer. */
    public boolean autoPickup;
    /** Cube half-width in blocks, 0..5; the visible side length is 2 * pickupRadius + 1. */
    public int pickupRadius = DEFAULT_PICKUP_RADIUS;
    /** Player whose channel access authorises ticking transfers for the current binding. */
    @Nullable
    public UUID boundBy;
    /** Interface owner recorded when placed; {@code null} lets the first configuring player claim it. */
    @Nullable
    public UUID owner;
    /** Transient: last binding validity seen by the server tick, used to notify open menus once on change. */
    public transient boolean lastBindingActive;

    private final InterfaceItemHandler externalHandler = new InterfaceItemHandler();
    private long infoVersion;

    public BlackholeInterfaceBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE_BE.get(), pos, state);
    }

    protected BlackholeInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ menu / info

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.superbia.artificial_blackhole_interface");
    }

    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new BlackholeInterfaceMenu(windowId, inventory, this, player);
    }

    public long infoVersion() {
        return this.infoVersion;
    }

    public void bumpInfoVersion() {
        this.infoVersion++;
    }

    public InterfaceItemHandler getExternalHandler() {
        return this.externalHandler;
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlackholeInterfaceBlockEntity be) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (be.isRemoved()) {
            return;
        }
        int phase = (int) Math.floorMod(pos.asLong(), (long) TRANSFER_INTERVAL_TICKS);
        if ((level.getGameTime() + phase) % TRANSFER_INTERVAL_TICKS != 0L) {
            return;
        }
        StorageManager manager = StorageManager.get(serverLevel.getServer());
        StorageInterfaceService.tick(be, manager);
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("SchemaVersion", SCHEMA_VERSION);
        tag.put("Items", ContainerHelper.saveAllItems(new CompoundTag(), this.items, registries));
        tag.putInt("Mode", this.mode);
        tag.putInt("FilterMode", this.filterMode);
        tag.putBoolean("AutoPickup", this.autoPickup);
        tag.putInt("PickupRadius", this.pickupRadius);
        ListTag filterTags = new ListTag();
        for (ItemStack filter : this.filters) {
            if (!filter.isEmpty()) {
                Tag saved = filter.copyWithCount(1).saveOptional(registries);
                if (saved instanceof CompoundTag compound) {
                    filterTags.add(compound);
                }
            }
        }
        tag.put("FilterItems", filterTags);
        ListTag tagIds = new ListTag();
        for (String entry : this.tagFilters) {
            if (entry != null && !entry.isEmpty()) {
                tagIds.add(StringTag.valueOf(entry));
            }
        }
        tag.put("FilterTags", tagIds);
        putUuid(tag, "BoundChannel", this.boundChannel);
        putUuid(tag, "BoundBy", this.boundBy);
        putUuid(tag, "Owner", this.owner);
        tag.putString("BoundChannelName", this.boundChannelName == null ? "" : this.boundChannelName);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < SLOT_COUNT; i++) {
            this.items.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, this.items, registries);
        this.mode = tag.getInt("Mode") == MODE_EXTRACT ? MODE_EXTRACT : MODE_INSERT;
        this.filterMode = tag.getInt("FilterMode") == FILTER_WHITELIST ? FILTER_WHITELIST : FILTER_BLACKLIST;
        this.autoPickup = tag.getBoolean("AutoPickup");
        this.pickupRadius = tag.contains("PickupRadius")
                ? Math.max(MIN_PICKUP_RADIUS, Math.min(MAX_PICKUP_RADIUS, tag.getInt("PickupRadius")))
                : DEFAULT_PICKUP_RADIUS;
        this.filters.clear();
        ListTag filterTags = tag.getList("FilterItems", Tag.TAG_COMPOUND);
        for (int i = 0; i < filterTags.size() && this.filters.size() < FILTER_LIMIT; i++) {
            ItemStack parsed = ItemStack.parseOptional(registries, filterTags.getCompound(i));
            if (parsed.isEmpty()) {
                continue;
            }
            ItemStack canonical = parsed.copyWithCount(1);
            if (!StorageInterfaceService.containsStack(this.filters, canonical)) {
                this.filters.add(canonical);
            }
        }
        this.tagFilters.clear();
        ListTag tagIds = tag.getList("FilterTags", Tag.TAG_STRING);
        for (int i = 0; i < tagIds.size(); i++) {
            String entry = tagIds.getString(i);
            if (entry == null || entry.isEmpty()
                    || this.filters.size() + this.tagFilters.size() >= FILTER_LIMIT) {
                continue;
            }
            if (!this.tagFilters.contains(entry)) {
                this.tagFilters.add(entry);
            }
        }
        this.boundChannel = getUuid(tag, "BoundChannel");
        this.boundBy = getUuid(tag, "BoundBy");
        this.owner = getUuid(tag, "Owner");
        this.boundChannelName = tag.getString("BoundChannelName");
        this.lastBindingActive = false;
    }

    private static void putUuid(CompoundTag tag, String prefix, @Nullable UUID id) {
        if (id != null) {
            tag.putLong(prefix + "Msb", id.getMostSignificantBits());
            tag.putLong(prefix + "Lsb", id.getLeastSignificantBits());
        }
    }

    @Nullable
    private static UUID getUuid(CompoundTag tag, String prefix) {
        if (tag.contains(prefix + "Msb") && tag.contains(prefix + "Lsb")) {
            return new UUID(tag.getLong(prefix + "Msb"), tag.getLong(prefix + "Lsb"));
        }
        return null;
    }

    // ------------------------------------------------------------------ buffer drops

    /** Drops every buffered stack into the world and clears the buffer. Server side only. */
    public void dropAllItems(ServerLevel level) {
        boolean changed = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack stack = this.items.get(i);
            if (!stack.isEmpty()) {
                Block.popResource(level, this.getBlockPos(), stack.copy());
                this.items.set(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            this.setChanged();
        }
    }

    // ------------------------------------------------------------------ Container (buffer view)

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!this.items.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return ItemStack.EMPTY;
        }
        return this.items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot < 0 || slot >= SLOT_COUNT || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = this.items.get(slot);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack split = existing.split(amount);
        if (existing.isEmpty()) {
            this.items.set(slot, ItemStack.EMPTY);
        }
        this.setChanged();
        return split;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return ItemStack.EMPTY;
        }
        ItemStack existing = this.items.get(slot);
        this.items.set(slot, ItemStack.EMPTY);
        return existing;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT) {
            return;
        }
        this.items.set(slot, stack == null ? ItemStack.EMPTY : stack);
        this.setChanged();
    }

    @Override
    public int getMaxStackSize() {
        return CONTAINER_STACK_LIMIT;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        boolean changed = false;
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!this.items.get(i).isEmpty()) {
                this.items.set(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            this.setChanged();
        }
    }

    // ------------------------------------------------------------------ capability view

    /**
     * Mode-aware item handler over the exact same 27 slots. Insert mode only accepts stacks that pass
     * the live filter and never extracts; extract mode only extracts and rejects every insertion.
     * Insert methods follow {@link ItemStackHandler} remainder semantics (the rejected part is returned).
     */
    public final class InterfaceItemHandler extends ItemStackHandler {
        public InterfaceItemHandler() {
            super(BlackholeInterfaceBlockEntity.this.items);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return BlackholeInterfaceBlockEntity.this.mode == MODE_INSERT
                    && StorageInterfaceService.passesFilter(BlackholeInterfaceBlockEntity.this, stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack == null || stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            BlackholeInterfaceBlockEntity be = BlackholeInterfaceBlockEntity.this;
            if (be.mode != MODE_INSERT || !StorageInterfaceService.passesFilter(be, stack)) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (BlackholeInterfaceBlockEntity.this.mode != MODE_EXTRACT) {
                return ItemStack.EMPTY;
            }
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            BlackholeInterfaceBlockEntity be = BlackholeInterfaceBlockEntity.this;
            if (be.mode != MODE_INSERT || stack == null || stack.isEmpty() || !StorageInterfaceService.passesFilter(be, stack)) {
                return;
            }
            // Insert-only view: never replace or shrink existing contents through the modifiable API.
            ItemStack existing = slot >= 0 && slot < SLOT_COUNT ? be.items.get(slot) : ItemStack.EMPTY;
            if (!existing.isEmpty()
                    && (!ItemStack.isSameItemSameComponents(existing, stack) || stack.getCount() < existing.getCount())) {
                return;
            }
            int limit = Math.min(CONTAINER_STACK_LIMIT, stack.getMaxStackSize());
            super.setStackInSlot(slot, stack.getCount() > limit ? stack.copyWithCount(limit) : stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return CONTAINER_STACK_LIMIT;
        }

        @Override
        protected void onContentsChanged(int slot) {
            BlackholeInterfaceBlockEntity.this.setChanged();
        }
    }
}
