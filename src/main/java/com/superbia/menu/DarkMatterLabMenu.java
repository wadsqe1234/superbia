package com.superbia.menu;

import com.superbia.block.DarkMatterLabBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 暗物质实验室菜单：催化剂槽（只收人造黑洞 ×1）+ 产出槽 + 玩家背包，
 * 另外同步两条数据：已累积 tick / 本周期总 tick（用于显示倒计时）。
 */
public class DarkMatterLabMenu extends AbstractContainerMenu {
    public static final int CONTAINER_SLOTS = 2;
    public static final int CATALYST_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;

    /** 贴图坐标（与 GUI 对齐）：催化剂 48,35；产出 112,35。 */
    public static final int CATALYST_X = 48;
    public static final int CATALYST_Y = 35;
    public static final int OUTPUT_X = 112;
    public static final int OUTPUT_Y = 35;

    private final Container container;
    private final ContainerData data;

    public DarkMatterLabMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, new SimpleContainer(CONTAINER_SLOTS), new SimpleContainerData(2));
    }

    public DarkMatterLabMenu(int windowId, Inventory inventory, Container container, ContainerData data) {
        super(com.superbia.ModMenus.DARK_MATTER_LAB.get(), windowId);
        this.container = container;
        this.data = data;

        // 催化剂槽：只能放 1 个人造黑洞
        this.addSlot(new Slot(container, DarkMatterLabBlockEntity.SLOT_CATALYST,
                CATALYST_X, CATALYST_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(com.superbia.ModItems.TINY_BLACKHOLE.get());
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });

        // 产出槽：只出不进
        this.addSlot(new Slot(container, DarkMatterLabBlockEntity.SLOT_OUTPUT,
                OUTPUT_X, OUTPUT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }

        this.addDataSlots(data);
    }

    /** 已累积 tick。 */
    public int getProgress() {
        return this.data.get(0);
    }

    /** 本周期总 tick（配置驱动，默认 6000 = 300 秒）。 */
    public int getTarget() {
        return Math.max(1, this.data.get(1));
    }

    /** 剩余 tick。 */
    public int getRemaining() {
        return Math.max(0, getTarget() - getProgress());
    }

    /** 剩余秒数（向上取整）。 */
    public int getRemainingSeconds() {
        return (getRemaining() + 19) / 20;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == OUTPUT_SLOT) {
                if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, result);
            } else if (index == CATALYST_SLOT) {
                if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // 背包 -> 催化剂槽（只有黑洞会允许放入）
                if (!this.moveItemStackTo(stack, CATALYST_SLOT, CATALYST_SLOT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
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
