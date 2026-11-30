package com.superbia.menu;

import com.superbia.block.PrideCompressorBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 傲慢凝聚器的菜单：输入槽 + 输出槽 + 玩家背包，外加一条进度数据（0..64000）。
 *
 * 客户端拿到的是占位 {@link SimpleContainer}（与工坊一致），进度通过 {@link ContainerData} 同步。
 */
public class PrideCompressorMenu extends AbstractContainerMenu {
    public static final int CONTAINER_SLOTS = 2;
    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;

    private final Container container;
    private final ContainerData data;

    /** 客户端构造（注册表用）。 */
    public PrideCompressorMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, new SimpleContainer(CONTAINER_SLOTS), new SimpleContainerData(1));
    }

    public PrideCompressorMenu(int windowId, Inventory inventory, Container container, ContainerData data) {
        super(com.superbia.ModMenus.PRIDE_COMPRESSOR.get(), windowId);
        this.container = container;
        this.data = data;

        // 输入槽：任何物品（方块实体自己会过滤本模组成品）
        // 坐标与贴图严格对齐，三段中轴对称：输入 48 / 进度 77..98 / 产出 112
        this.addSlot(new Slot(container, PrideCompressorBlockEntity.SLOT_INPUT, 48, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return !PrideCompressorBlockEntity.isOwnProduct(stack);
            }
        });

        // 输出槽：只出不进
        this.addSlot(new Slot(container, PrideCompressorBlockEntity.SLOT_OUTPUT, 112, 35) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        // 玩家背包 3x9
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        // 快捷栏
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }

        this.addDataSlots(data);
    }

    public int getProgress() {
        return this.data.get(0);
    }

    public int getTarget() {
        return PrideCompressorBlockEntity.target();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == OUTPUT_SLOT) {
                // 输出 → 背包
                if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, result);
            } else if (index == INPUT_SLOT) {
                return ItemStack.EMPTY;      // 输入槽是吞入式，不允许取出
            } else {
                // 背包 → 输入槽
                if (!this.moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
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
