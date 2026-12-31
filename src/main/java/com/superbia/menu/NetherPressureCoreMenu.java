package com.superbia.menu;

import com.superbia.block.CookerCoreBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 下界高压锅的菜单：样本槽 + 原料槽 + 产出槽 + 玩家背包，附带压力（0..64）同步。
 */
public class NetherPressureCoreMenu extends AbstractContainerMenu {
    public static final int CONTAINER_SLOTS = 3;
    public static final int CATALYST_SLOT = 0;
    public static final int INPUT_SLOT = 1;
    public static final int OUTPUT_SLOT = 2;

    private final Container container;
    private final ContainerData data;

    /** 客户端构造（注册表用）。 */
    public NetherPressureCoreMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, new SimpleContainer(CONTAINER_SLOTS), new SimpleContainerData(4));
    }

    public NetherPressureCoreMenu(int windowId, Inventory inventory, Container container, ContainerData data) {
        super(com.superbia.ModMenus.NETHER_PRESSURE_CORE.get(), windowId);
        this.container = container;
        this.data = data;

        // 样本槽（38,30）：只能放远古残骸，且只允许 1 个
        this.addSlot(new Slot(container, CookerCoreBlockEntity.SLOT_CATALYST, 38, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.ANCIENT_DEBRIS);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });

        // 原料槽（90,30）：只放下界岩 / 玄武岩 / 黑石
        this.addSlot(new Slot(container, CookerCoreBlockEntity.SLOT_INPUT, 90, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return CookerCoreBlockEntity.pointsOf(stack) > 0;
            }
        });

        // 产出槽（146,30）：只出不进
        this.addSlot(new Slot(container, CookerCoreBlockEntity.SLOT_OUTPUT, 146, 30) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 134 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 192));
        }

        this.addDataSlots(data);
    }

    public int getProgress() {
        // Internal pressure may keep a 65..67 surplus while blocked; the GUI displays 0..64.
        return Math.max(0, Math.min(this.data.get(0), CookerCoreBlockEntity.TARGET));
    }

    public boolean hasCatalyst() {
        return this.data.get(1) != 0;
    }

    public int getLava() {
        return this.data.get(3);
    }

    public int getTarget() {
        return CookerCoreBlockEntity.TARGET;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return result;
        }
        ItemStack stack = slot.getItem();
        result = stack.copy();

        if (index == OUTPUT_SLOT) {
            if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (index == CATALYST_SLOT || index == INPUT_SLOT) {
            if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), false)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 背包 → 样本槽优先（远古残骸），否则原料槽
            if (stack.is(Items.ANCIENT_DEBRIS)) {
                if (!this.moveItemStackTo(stack, CATALYST_SLOT, CATALYST_SLOT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (CookerCoreBlockEntity.pointsOf(stack) > 0) {
                if (!this.moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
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
        if (this.container instanceof net.minecraft.world.level.block.entity.BlockEntity be) {
            return net.minecraft.world.Container.stillValidBlockEntity(be, player);
        }
        return true;
    }
}
