package com.superbia.block;

import com.mojang.serialization.Codec;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Block entity of the Black Hole Interface: a 27-slot physical buffer barrel plus the transfer
 * configuration (bound channel, transfer mode, filter mode and canonical filter list).
 *
 * <p>The buffer is a real {@link Container} for {@link BlackholeInterfaceMenu}. The item-handler
 * capability exposes a mode-aware view of the same slots: in insert mode external handlers may only
 * insert items accepted by the filter; in extract mode they may only extract. Internal channel
 * transfers are driven by {@link #serverTick} and touch {@link #items} directly.</p>
 *
 * <p>Target-26 adaptation: persistence uses {@link ValueOutput}/{@link ValueInput} and
 * {@link ItemStackTemplate} for the canonical filter stacks; the old {@code onRemove} drop is
 * performed once from {@link #preRemoveSideEffects(BlockPos, BlockState)}. The external handler still
 * extends NeoForge's {@link ItemStackHandler}, which exists on target but is deprecated for removal.</p>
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
    private final InterfaceItemResourceHandler resourceHandler = new InterfaceItemResourceHandler(this);
    private long infoVersion;

    public BlackholeInterfaceBlockEntity(BlockPos pos, BlockState state) {
        this(InterfaceRegistrations.BLOCK_ENTITY.get(), pos, state);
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

    /** Target-26 transactional item capability view; shares the same slots and rules as the external handler. */
    public InterfaceItemResourceHandler getResourceHandler() {
        return this.resourceHandler;
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlackholeInterfaceBlockEntity be) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("SchemaVersion", SCHEMA_VERSION);
        // Same nesting as the old "Items" compound built by ContainerHelper.saveAllItems.
        ValueOutput itemsOut = output.child("Items");
        ContainerHelper.saveAllItems(itemsOut, this.items);
        output.putInt("Mode", this.mode);
        output.putInt("FilterMode", this.filterMode);
        output.putBoolean("AutoPickup", this.autoPickup);
        output.putInt("PickupRadius", this.pickupRadius);
        // Old ItemStack.saveOptional(HolderLookup) is gone; each filter is a canonical count-1 stack
        // stored through the target ItemStackTemplate codec (item id + count + components patch).
        ValueOutput.TypedOutputList<ItemStackTemplate> filterTags = output.list("FilterItems", ItemStackTemplate.CODEC);
        for (ItemStack filter : this.filters) {
            if (!filter.isEmpty()) {
                filterTags.add(ItemStackTemplate.fromNonEmptyStack(filter.copyWithCount(1)));
            }
        }
        ValueOutput.TypedOutputList<String> tagIds = output.list("FilterTags", Codec.STRING);
        for (String entry : this.tagFilters) {
            if (entry != null && !entry.isEmpty()) {
                tagIds.add(entry);
            }
        }
        putUuid(output, "BoundChannel", this.boundChannel);
        putUuid(output, "BoundBy", this.boundBy);
        putUuid(output, "Owner", this.owner);
        output.putString("BoundChannelName", this.boundChannelName == null ? "" : this.boundChannelName);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int i = 0; i < SLOT_COUNT; i++) {
            this.items.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(input.childOrEmpty("Items"), this.items);
        this.mode = input.getIntOr("Mode", 0) == MODE_EXTRACT ? MODE_EXTRACT : MODE_INSERT;
        this.filterMode = input.getIntOr("FilterMode", 0) == FILTER_WHITELIST ? FILTER_WHITELIST : FILTER_BLACKLIST;
        this.autoPickup = input.getBooleanOr("AutoPickup", false);
        Optional<Integer> savedRadius = input.getInt("PickupRadius");
        this.pickupRadius = savedRadius.isPresent()
                ? Math.max(MIN_PICKUP_RADIUS, Math.min(MAX_PICKUP_RADIUS, savedRadius.get()))
                : DEFAULT_PICKUP_RADIUS;
        this.filters.clear();
        for (ItemStackTemplate template : input.listOrEmpty("FilterItems", ItemStackTemplate.CODEC)) {
            if (this.filters.size() >= FILTER_LIMIT) {
                break;
            }
            // create() is strict: malformed/invalid stacks come back empty and are skipped, as the
            // old ItemStack.parseOptional path did.
            ItemStack parsed = template.create();
            if (parsed.isEmpty()) {
                continue;
            }
            ItemStack canonical = parsed.copyWithCount(1);
            if (!StorageInterfaceService.containsStack(this.filters, canonical)) {
                this.filters.add(canonical);
            }
        }
        this.tagFilters.clear();
        for (String entry : input.listOrEmpty("FilterTags", Codec.STRING)) {
            if (entry == null || entry.isEmpty()
                    || this.filters.size() + this.tagFilters.size() >= FILTER_LIMIT) {
                continue;
            }
            if (!this.tagFilters.contains(entry)) {
                this.tagFilters.add(entry);
            }
        }
        this.boundChannel = getUuid(input, "BoundChannel");
        this.boundBy = getUuid(input, "BoundBy");
        this.owner = getUuid(input, "Owner");
        this.boundChannelName = input.getStringOr("BoundChannelName", "");
        this.lastBindingActive = false;
    }

    private static void putUuid(ValueOutput output, String prefix, @Nullable UUID id) {
        if (id != null) {
            output.putLong(prefix + "Msb", id.getMostSignificantBits());
            output.putLong(prefix + "Lsb", id.getLeastSignificantBits());
        }
    }

    @Nullable
    private static UUID getUuid(ValueInput input, String prefix) {
        Optional<Long> msb = input.getLong(prefix + "Msb");
        Optional<Long> lsb = input.getLong(prefix + "Lsb");
        if (msb.isPresent() && lsb.isPresent()) {
            return new UUID(msb.get(), lsb.get());
        }
        return null;
    }

    // ------------------------------------------------------------------ buffer drops

    /**
     * Target-26 replacement for the old {@code Block#onRemove} drop. {@code LevelChunk} calls this on
     * the logical server after the chunk state has been swapped but before the block entity is
     * removed, and only for side-effectful removals (normal breaking, explosions, commands). Chunk
     * unload and {@code UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS} removals never reach here, so they
     * cannot drop or clear the buffer.
     *
     * <p>Vanilla pistons cannot move this block at all: it has a block entity and
     * {@code PistonBaseBlock.isPushable} ends with {@code !state.hasBlockEntity()}. As defense in
     * depth for callers that force a piston move, removal while an adjacent moving piston already
     * carries this block is ignored, matching the old {@code !movedByPiston} guard.</p>
     *
     * <p>The target base implementation would call {@code Containers.dropContents} because this
     * entity implements {@link Container}. We deliberately drop through {@link #dropAllItems}
     * first: it pops copies and clears every slot, so the base call afterwards finds only empty
     * slots and cannot drop a second time. One-shot, no duplication and no swallowed stacks.</p>
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (isCarriedByMovingPiston(serverLevel, pos, state)) {
            return;
        }
        this.dropAllItems(serverLevel);
        super.preRemoveSideEffects(pos, state);
    }

    private static boolean isCarriedByMovingPiston(ServerLevel level, BlockPos pos, BlockState oldState) {
        for (Direction direction : Direction.values()) {
            BlockPos neighbour = pos.relative(direction);
            if (level.getBlockEntity(neighbour) instanceof PistonMovingBlockEntity moving
                    && !moving.isSourcePiston()
                    && moving.getMovedState().is(oldState.getBlock())
                    && pos.equals(neighbour.relative(moving.getPushDirection().getOpposite()))) {
                return true;
            }
        }
        return false;
    }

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
    @SuppressWarnings({"deprecation", "removal"})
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
