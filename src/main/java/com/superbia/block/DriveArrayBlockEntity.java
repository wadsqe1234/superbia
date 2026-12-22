package com.superbia.block;

import com.superbia.ModBlocks;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.menu.DriveArrayMenu;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ArrayDriveSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Block entity of the Artificial Black Hole Drive Array: holds the physical drive slots (10) and the
 * channel binding. The authoritative channel contents live in world data ({@code SuperbiaStorageData});
 * this entity only stores which drive stacks are physically installed.
 *
 * <p>Called only on the logical server unless noted. Slots are exposed to players only through
 * {@link DriveArrayMenu} / {@link #createBayContainer()}; no item-handler capability is registered.</p>
 */
public class DriveArrayBlockEntity extends BlockEntity implements MenuProvider {
    public static final int SCHEMA_VERSION = 1;
    public static final int SLOT_COUNT = StorageLimits.MAX_DRIVES;

    public UUID arrayId;
    /** Channel this array is bound to, or {@code null}. */
    public UUID boundChannel;
    /** Physical drive stacks; each non-empty entry is a single Artificial Black Hole Drive item. */
    public NonNullList<ItemStack> drives = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);

    public transient boolean initialized;
    public transient boolean broken;
    public transient boolean clientOnly;
    /** Channel carried by the item that placed this array; consumed by {@link StorageManager#onArrayPlaced}. */
    public transient UUID placedChannel;

    private long infoVersion;

    public DriveArrayBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlocks.ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY_BE.get(), pos, state);
    }

    protected DriveArrayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.arrayId = UUID.randomUUID();
    }

    // ------------------------------------------------------------------ menu / info

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.superbia.artificial_blackhole_drive_array");
    }

    @Override
    public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
        return new DriveArrayMenu(windowId, inventory, this, player);
    }

    public long infoVersion() {
        return this.infoVersion;
    }

    public void bumpInfoVersion() {
        this.infoVersion++;
    }

    /** Ten-slot container view that routes every write through {@link StorageBayService#trySetBaySlot}. */
    public Container createBayContainer() {
        return new BayContainer();
    }

    // ------------------------------------------------------------------ persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("SchemaVersion", SCHEMA_VERSION);
        tag.putLong("ArrayIdMsb", this.arrayId.getMostSignificantBits());
        tag.putLong("ArrayIdLsb", this.arrayId.getLeastSignificantBits());
        if (this.boundChannel != null) {
            tag.putLong("BoundChannelMsb", this.boundChannel.getMostSignificantBits());
            tag.putLong("BoundChannelLsb", this.boundChannel.getLeastSignificantBits());
        }
        CompoundTag drivesTag = new CompoundTag();
        ContainerHelper.saveAllItems(drivesTag, this.drives, registries);
        tag.put("Drives", drivesTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.drives = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        if (tag.contains("ArrayIdMsb") && tag.contains("ArrayIdLsb")) {
            this.arrayId = new UUID(tag.getLong("ArrayIdMsb"), tag.getLong("ArrayIdLsb"));
        } else {
            this.arrayId = UUID.randomUUID();
        }
        if (tag.contains("BoundChannelMsb") && tag.contains("BoundChannelLsb")) {
            this.boundChannel = new UUID(tag.getLong("BoundChannelMsb"), tag.getLong("BoundChannelLsb"));
        } else {
            this.boundChannel = null;
        }
        CompoundTag drivesTag = tag.getCompound("Drives");
        if (!drivesTag.isEmpty()) {
            ContainerHelper.loadAllItems(drivesTag, this.drives, registries);
        }
        this.initialized = false;
        this.broken = false;
        this.placedChannel = null;
    }

    // ------------------------------------------------------------------ item component bridge

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        ArrayDriveContents contents = input.get(ModDataComponents.ARRAY_DRIVES.get());
        if (contents != null) {
            for (ArrayDriveSlot entry : contents.entries()) {
                ItemStack stack = entry.stack();
                if (!stack.isEmpty() && stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
                    int slot = entry.slot();
                    if (slot >= 0 && slot < SLOT_COUNT) {
                        this.drives.set(slot, stack.copyWithCount(1));
                    }
                }
            }
        }
        UUID channel = input.get(ModDataComponents.ARRAY_CHANNEL.get());
        if (channel != null) {
            this.placedChannel = channel;
        }
        // Consume the display-only cached name so it is not retained as a stray block-entity component.
        input.get(ModDataComponents.ARRAY_CHANNEL_NAME.get());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        List<ArrayDriveSlot> entries = new ArrayList<>();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            ItemStack stack = this.drives.get(slot);
            if (!stack.isEmpty()) {
                entries.add(new ArrayDriveSlot(slot, stack.copyWithCount(1)));
            }
        }
        if (!entries.isEmpty()) {
            builder.set(ModDataComponents.ARRAY_DRIVES.get(), new ArrayDriveContents(entries));
        }
        if (this.boundChannel != null) {
            builder.set(ModDataComponents.ARRAY_CHANNEL.get(), this.boundChannel);
        }
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, DriveArrayBlockEntity be) {
        if (level.isClientSide) {
            return;
        }
        if (!be.initialized && !be.broken) {
            StorageManager.get(level.getServer()).onArrayLoaded(be);
        }
    }

    // ------------------------------------------------------------------ bay container view

    /** 10-slot view over {@link #drives}; all mutations go through {@link StorageBayService#trySetBaySlot}. */
    public final class BayContainer implements Container {
        @Override
        public int getContainerSize() {
            return SLOT_COUNT;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < SLOT_COUNT; i++) {
                if (!DriveArrayBlockEntity.this.drives.get(i).isEmpty()) {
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
            ItemStack existing = DriveArrayBlockEntity.this.drives.get(slot);
            // Vanilla slot logic mutates the stack it reads (split/shrink/grow) before calling setItem.
            // Expose a defensive copy so every real change goes through trySetBaySlot and a rejected
            // write can never alter the installed drive in place.
            return existing.isEmpty() ? ItemStack.EMPTY : existing.copy();
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot < 0 || slot >= SLOT_COUNT || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack existing = DriveArrayBlockEntity.this.drives.get(slot);
            if (existing.isEmpty()) {
                return ItemStack.EMPTY;
            }
            // trySetBaySlot refreshes the drive_stats component on `existing` in place before clearing the
            // slot, so copy the stack afterwards to hand out the up-to-date stats.
            StorageFeedback result = StorageBayService.trySetBaySlot(DriveArrayBlockEntity.this, slot, ItemStack.EMPTY);
            return result == StorageFeedback.OK ? existing.copyWithCount(1) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, 1);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            StorageBayService.trySetBaySlot(DriveArrayBlockEntity.this, slot,
                    stack == null ? ItemStack.EMPTY : stack);
        }

        @Override
        public void setChanged() {
            DriveArrayBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(DriveArrayBlockEntity.this, player);
        }

        @Override
        public void clearContent() {
            for (int slot = 0; slot < SLOT_COUNT; slot++) {
                if (!DriveArrayBlockEntity.this.drives.get(slot).isEmpty()) {
                    StorageBayService.trySetBaySlot(DriveArrayBlockEntity.this, slot, ItemStack.EMPTY);
                }
            }
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return !stack.isEmpty() && stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
        }
    }
}
