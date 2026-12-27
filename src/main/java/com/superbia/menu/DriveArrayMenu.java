package com.superbia.menu;

import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Drive array bay menu.
 *
 * <p>Slot layout (46 slots): 0..9 = drive bays (2 rows × 5 columns), 10..36 = player main inventory
 * (3 × 9), 37..45 = hotbar. Slot coordinates match {@code DriveArrayScreen} (screen not migrated yet).</p>
 *
 * <p>Target-26 adaptation: copied unchanged from the upstream line; the target {@code Slot},
 * {@code SimpleContainer}, {@code AbstractContainerMenu} and {@code MenuType} signatures used here
 * still match. Registered in {@code ModMenus}; no client screen factory is added.</p>
 */
public class DriveArrayMenu extends AbstractContainerMenu {
    public static final int DRIVE_SLOTS = StorageLimits.MAX_DRIVES;
    public static final int DRIVE_SLOT_START = 0;
    public static final int PLAYER_INV_START = DRIVE_SLOTS;
    public static final int MAIN_INV_SLOTS = 27;
    public static final int HOTBAR_SLOTS = 9;
    public static final int PLAYER_INV_END = PLAYER_INV_START + MAIN_INV_SLOTS + HOTBAR_SLOTS;

    public static final int DRIVE_COLS = 5;
    /** Top-left slot icon position: the 5x2 drive bays are centred in the upper-left region. */
    public static final int DRIVE_X = 41;
    public static final int DRIVE_Y = 60;
    public static final int DRIVE_STEP = 24;
    /** Player inventory wells span x=16..177, centred in the lower-left region (same centre as the bays). */
    public static final int INV_X = 17;
    public static final int MAIN_INV_Y = 132;
    public static final int HOTBAR_Y = 190;

    @Nullable
    private final DriveArrayBlockEntity be;
    private final Container bayContainer;
    private final BlockPos pos;
    @Nullable
    private final UUID viewerId;
    private long lastSentInfoVersion = -1L;

    /** Client-side factory constructor (the block entity is not available on the client). */
    public DriveArrayMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, null, new SimpleContainer(DRIVE_SLOTS), BlockPos.ZERO, null);
    }

    /** Server constructor without a viewer reference. */
    public DriveArrayMenu(int windowId, Inventory inventory, DriveArrayBlockEntity be) {
        this(windowId, inventory, be, be.createBayContainer(), be.getBlockPos(), null);
    }

    /** Server constructor used by {@link DriveArrayBlockEntity#createMenu}; remembers the viewer for bay info pushes. */
    public DriveArrayMenu(int windowId, Inventory inventory, DriveArrayBlockEntity be, Player viewer) {
        this(windowId, inventory, be, be.createBayContainer(), be.getBlockPos(),
                viewer == null ? null : viewer.getUUID());
    }

    private DriveArrayMenu(int windowId, Inventory inventory, @Nullable DriveArrayBlockEntity be,
                           Container bayContainer, BlockPos pos, @Nullable UUID viewerId) {
        super(com.superbia.block.DriveArrayRegistrations.MENU.get(), windowId);
        this.be = be;
        this.bayContainer = bayContainer;
        this.pos = pos;
        this.viewerId = viewerId;

        for (int i = 0; i < DRIVE_SLOTS; i++) {
            int col = i % DRIVE_COLS;
            int row = i / DRIVE_COLS;
            this.addSlot(new DriveArraySlot(bayContainer, i,
                    DRIVE_X + col * DRIVE_STEP, DRIVE_Y + row * DRIVE_STEP));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, INV_X + col * 18, MAIN_INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    @Nullable
    public DriveArrayBlockEntity be() {
        return this.be;
    }

    public BlockPos pos() {
        return this.pos;
    }

    public Container bayContainer() {
        return this.bayContainer;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        DriveArrayBlockEntity entity = this.be;
        if (entity == null || this.viewerId == null) {
            return;
        }
        if (!(entity.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (entity.infoVersion() == this.lastSentInfoVersion) {
            return;
        }
        ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(this.viewerId);
        if (viewer != null) {
            this.lastSentInfoVersion = entity.infoVersion();
            StorageBayService.sendBayInfo(viewer, entity);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        if (index < DRIVE_SLOTS) {
            // Bay -> player inventory.
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Player inventory -> bay: only drives, and only when this player may modify the bay.
            if (!stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
                return ItemStack.EMPTY;
            }
            if (player instanceof ServerPlayer sp && this.be != null
                    && !StorageBayService.canModifyDrives(sp, this.be)) {
                return ItemStack.EMPTY;
            }
            if (!this.moveItemStackTo(stack, DRIVE_SLOT_START, DRIVE_SLOT_START + DRIVE_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.be == null) {
            return true;
        }
        return Container.stillValidBlockEntity(this.be, player);
    }

    /** Drive bays are single-slot click targets; never spread a carried stack across several bays. */
    @Override
    public boolean canDragTo(Slot slot) {
        return !(slot instanceof DriveArraySlot);
    }

    /** Bay slot: accepts only Artificial Black Hole Drives; pickup requires bay modification rights. */
    public class DriveArraySlot extends Slot {
        public DriveArraySlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (stack == null || stack.isEmpty() || !stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
                return false;
            }
            // Server side: inserting into a bound bay additionally requires bay modification rights.
            DriveArrayBlockEntity entity = DriveArrayMenu.this.be;
            UUID viewerId = DriveArrayMenu.this.viewerId;
            if (entity != null && viewerId != null && entity.getLevel() instanceof ServerLevel level) {
                ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(viewerId);
                if (viewer == null) {
                    return false;
                }
                if (!StorageBayService.canModifyDrives(viewer, entity)) {
                    StorageManager.get(level.getServer()).sendFeedback(viewer, StorageFeedback.NOT_OWNER);
                    return false;
                }
                // Only report the slot as writable when the authoritative write would be accepted,
                // otherwise vanilla would already have moved the stack off the cursor.
                StorageFeedback result = StorageBayService.diagnoseBaySlot(entity, this.getSlotIndex(), stack);
                if (result != StorageFeedback.OK) {
                    // The vanilla slot contract also calls mayPlace with the already installed stack
                    // while checking whether a slot may be modified; that probe is not a user action.
                    ItemStack installed = entity.drives.get(this.getSlotIndex());
                    UUID installedId = installed.isEmpty() ? null : installed.get(ModDataComponents.DRIVE_ID.get());
                    UUID candidateId = stack.get(ModDataComponents.DRIVE_ID.get());
                    boolean installedProbe = !installed.isEmpty() && installedId != null && installedId.equals(candidateId);
                    if (!installedProbe) {
                        StorageManager.get(level.getServer()).sendFeedback(viewer, result);
                    }
                }
                return result == StorageFeedback.OK;
            }
            return true;
        }

        @Override
        public boolean mayPickup(Player player) {
            DriveArrayBlockEntity entity = DriveArrayMenu.this.be;
            if (entity == null) {
                return true;
            }
            if (player instanceof ServerPlayer sp) {
                return StorageBayService.canModifyDrives(sp, entity);
            }
            return true;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
