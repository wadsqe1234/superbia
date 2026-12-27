package com.superbia.menu;

import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.storage.StorageInterfaceService;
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
 * Black hole interface menu (63 slots): 0..26 = the interface buffer (3 rows x 9 columns),
 * 27..53 = player main inventory, 54..62 = hotbar. Slot coordinates match
 * {@code BlackholeInterfaceScreen} (480 x 300 logical panel).
 *
 * <p>Target-26 adaptation: the old menu layout is unchanged; the {@code MenuType} reference
 * points at the registered {@link InterfaceRegistrations#MENU} holder. The screen is bound in
 * {@code ClientMenuScreens} and the interface payloads are registered by {@code InterfaceNetworking}.</p>
 */
public class BlackholeInterfaceMenu extends AbstractContainerMenu {
    public static final int INTERFACE_SLOTS = BlackholeInterfaceBlockEntity.SLOT_COUNT;
    public static final int INTERFACE_SLOT_START = 0;
    public static final int PLAYER_INV_START = INTERFACE_SLOTS;
    public static final int MAIN_INV_SLOTS = 27;
    public static final int HOTBAR_SLOTS = 9;
    public static final int PLAYER_INV_END = PLAYER_INV_START + MAIN_INV_SLOTS + HOTBAR_SLOTS;
    public static final int TOTAL_SLOTS = PLAYER_INV_END;

    public static final int INTERFACE_COLS = 9;
    public static final int INTERFACE_X = 24;
    public static final int INTERFACE_Y = 48;
    public static final int INV_X = 24;
    public static final int MAIN_INV_Y = 132;
    public static final int HOTBAR_Y = 192;

    @Nullable
    private final BlackholeInterfaceBlockEntity be;
    private final BlockPos pos;
    @Nullable
    private final UUID viewerId;
    private long lastSentInfoVersion = -1L;

    /** Client-side factory constructor (the block entity is not available on the client). */
    public BlackholeInterfaceMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, null, new SimpleContainer(INTERFACE_SLOTS), BlockPos.ZERO, null);
    }

    /** Server constructor used by {@link BlackholeInterfaceBlockEntity#createMenu}. */
    public BlackholeInterfaceMenu(int windowId, Inventory inventory, BlackholeInterfaceBlockEntity be, Player viewer) {
        this(windowId, inventory, be, be, be.getBlockPos(), viewer == null ? null : viewer.getUUID());
    }

    private BlackholeInterfaceMenu(int windowId, Inventory inventory, @Nullable BlackholeInterfaceBlockEntity be,
                                   Container buffer, BlockPos pos, @Nullable UUID viewerId) {
        super(InterfaceRegistrations.MENU.get(), windowId);
        this.be = be;
        this.pos = pos;
        this.viewerId = viewerId;

        for (int i = 0; i < INTERFACE_SLOTS; i++) {
            int col = i % INTERFACE_COLS;
            int row = i / INTERFACE_COLS;
            this.addSlot(new Slot(buffer, i, INTERFACE_X + col * 18, INTERFACE_Y + row * 18));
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
    public BlackholeInterfaceBlockEntity be() {
        return this.be;
    }

    public BlockPos pos() {
        return this.pos;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        BlackholeInterfaceBlockEntity entity = this.be;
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
            StorageInterfaceService.sendInfo(viewer, entity);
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
        if (index < INTERFACE_SLOTS) {
            // Interface buffer -> player inventory.
            if (!this.moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Player inventory -> interface buffer.
            if (!this.moveItemStackTo(stack, INTERFACE_SLOT_START, INTERFACE_SLOT_START + INTERFACE_SLOTS, false)) {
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
}
