package com.superbia.menu;

import com.superbia.block.OriginAnalystBlockEntity;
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
 * 本源解析器菜单：材料槽 + 黑洞槽 + 产出槽。
 *
 * 同步三条数据：已累积份数 / 目标份数 / 当前配方号(+1)。
 */
public class OriginAnalystMenu extends AbstractContainerMenu {
    public static final int CONTAINER_SLOTS = 3;

    /** 贴图坐标（与 GUI 对齐）。 */
    public static final int INPUT_X = 44;
    public static final int INPUT_Y = 31;
    public static final int CATALYST_X = 88;
    public static final int CATALYST_Y = 31;
    public static final int OUTPUT_X = 140;
    public static final int OUTPUT_Y = 31;

    private final Container container;
    private final ContainerData data;

    public OriginAnalystMenu(int windowId, Inventory inventory) {
        this(windowId, inventory, new SimpleContainer(CONTAINER_SLOTS), new SimpleContainerData(3));
    }

    public OriginAnalystMenu(int windowId, Inventory inventory, Container container, ContainerData data) {
        super(com.superbia.ModMenus.PRIDE_ORIGIN_ANALYST.get(), windowId);
        this.container = container;
        this.data = data;

        // 材料槽：只收九种之一，开始加工后只收同一种
        this.addSlot(new Slot(container, OriginAnalystBlockEntity.SLOT_INPUT, INPUT_X, INPUT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                int idx = OriginAnalystBlockEntity.indexOfMaterial(stack.getItem());
                int active = getRecipeIndex();
                return idx >= 0 && (active < 0 || active == idx);
            }
        });

        // 黑洞槽：最多放 64 个人造黑洞，每次产出消耗 1 个
        this.addSlot(new Slot(container, OriginAnalystBlockEntity.SLOT_CATALYST, CATALYST_X, CATALYST_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(com.superbia.ModItems.TINY_BLACKHOLE.get());
            }

            @Override
            public int getMaxStackSize() {
                return 64;
            }
        });

        // 产出槽：只出不进
        this.addSlot(new Slot(container, OriginAnalystBlockEntity.SLOT_OUTPUT, OUTPUT_X, OUTPUT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 162));
        }

        this.addDataSlots(data);
    }

    public int getProgress() {
        return this.data.get(0);
    }

    public int getTarget() {
        return Math.max(1, this.data.get(1));
    }

    /** 当前配方号；-1 表示尚未锁定材料。 */
    public int getRecipeIndex() {
        return this.data.get(2) - 1;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == OriginAnalystBlockEntity.SLOT_OUTPUT) {
                if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, result);
            } else if (index < CONTAINER_SLOTS) {
                if (!this.moveItemStackTo(stack, CONTAINER_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // 背包 → 黑洞槽优先，失败后尝试材料槽
                if (!this.moveItemStackTo(stack, OriginAnalystBlockEntity.SLOT_CATALYST,
                        OriginAnalystBlockEntity.SLOT_CATALYST + 1, false)
                        && !this.moveItemStackTo(stack, OriginAnalystBlockEntity.SLOT_INPUT,
                        OriginAnalystBlockEntity.SLOT_INPUT + 1, false)) {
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
