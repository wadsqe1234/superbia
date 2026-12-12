package com.superbia.menu;

import com.superbia.ModMenus;
import com.superbia.block.PrideCraftingTableBlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 傲慢工坊的容器菜单：81 输入 + 1 结果 + 36 玩家背包 = 118 个槽位。
 *
 * 布局（与 GUI 贴图 218x274 对齐）：
 * <pre>
 *   9x9 网格 : x 8..170, y 18..180   （每格 18px）
 *   结果槽   : x 186, y 18
 *   玩家背包 : y 190/208/226（3 行）
 *   快捷栏   : y 248
 * </pre>
 *
 * 结果由 {@link PrideCraftingTableBlockEntity#refreshResult()} 在服务端求解，客户端只收同步：
 * 所以这里每次点击后都主动刷新一次（原版合成台靠 ResultSlot 内部逻辑，9x9 没有对应实现）。
 */
public class PrideCraftingTableMenu extends AbstractContainerMenu {
    public static final int GRID = 9;
    public static final int INPUT_SLOTS = GRID * GRID;          // 81
    public static final int RESULT_SLOT = INPUT_SLOTS;          // 81
    public static final int CONTAINER_SLOTS = INPUT_SLOTS + 1;  // 82

    private static final int PLAYER_START = CONTAINER_SLOTS;    // 82
    private static final int PLAYER_END = PLAYER_START + 36;    // 118

    public static final int GRID_X = 8;
    /** 网格起点：上方留出标题行（titleLabelY=6，字体 8px 高，到 14 结束，上下各留 3~6px）。 */
    public static final int GRID_Y = 20;
    public static final int RESULT_X = 186;
    /**
     * 产物格纵向对齐网格的**第 5 行**（索引 4）——9 行的正中，与原版 3x3 工作台"产物在中间行右侧"
     * 的观感一致。数值 = {@code GRID_Y + 4 * 18}；这里写字面量是因为贴图生成脚本按字面量解析常量。
     */
    public static final int RESULT_Y = 92;
    public static final int INV_Y = 194;
    public static final int HOTBAR_Y = 252;
    /** 可见面板尺寸（贴在 256xN 画布左上角）。 */
    public static final int IMAGE_WIDTH = 218;
    public static final int IMAGE_HEIGHT = 278;

    private final Container container;
    /** 打开界面的玩家（用于按人判定研发解锁）。 */
    private final net.minecraft.world.entity.player.Player owner;

    public PrideCraftingTableMenu(int windowId, Inventory playerInventory, Container container) {
        super(ModMenus.PRIDE_CRAFTING_TABLE.get(), windowId);
        checkContainerSize(container, CONTAINER_SLOTS);
        this.container = container;
        this.owner = playerInventory.player;
        container.startOpen(playerInventory.player);

        // 81 个输入格
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                this.addSlot(new Slot(container, col + row * GRID,
                        GRID_X + col * 18, GRID_Y + row * 18));
            }
        }

        // 打开界面时按当前玩家刷新一次产物显示（未解锁则不显示产物）
        if (container instanceof PrideCraftingTableBlockEntity forgeForOpen) {
            forgeForOpen.refreshResult(this.owner);
        }

        // 结果槽：不能放入，取出时消耗输入
        this.addSlot(new Slot(container, RESULT_SLOT, RESULT_X, RESULT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public boolean mayPickup(Player player) {
                return com.superbia.research.ResearchManager.isUnlocked(
                        player, unlockGroup());
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                consumeInputs();
                super.onTake(player, stack);
                refreshResult();
            }
        });

        // 玩家背包 3 行
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        GRID_X + col * 18, INV_Y + row * 18));
            }
        }
        // 快捷栏
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, GRID_X + col * 18, HOTBAR_Y));
        }

        refreshResult();
    }

    /** 每个输入格消耗 1（与"矩形外必须为空"的匹配规则一致，所以只需要按格扣）。 */
    private void consumeInputs() {
        for (int i = 0; i < INPUT_SLOTS; i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) {
                container.removeItem(i, 1);
            }
        }
        container.setChanged();
    }

    private void refreshResult() {
        refreshResult(this.owner);
    }

    /** 让方块实体按"当前查看者"决定是否显示产物。 */
    private void refreshResult(Player viewer) {
        // 客户端拿的是占位容器，所有求解只在方块实体（服务端）上做
        if (container instanceof PrideCraftingTableBlockEntity forge) {
            forge.refreshResult(viewer);
        }
    }

    /** 当前配方所需的研发锁组（容器不是本方块实体时视为无要求）。 */
    private String unlockGroup() {
        return container instanceof com.superbia.block.PrideCraftingTableBlockEntity forge
                ? forge.unlockGroup() : "";
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId == RESULT_SLOT
                && !com.superbia.research.ResearchManager.isUnlocked(player, unlockGroup())) {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "research.superbia.locked_recipe"), true);
            }
            refreshResult();
            return;
        }
        super.clicked(slotId, button, clickType, player);
        refreshResult();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack inSlot = slot.getItem();

        if (index == RESULT_SLOT) {
            // shift+点击结果：先搬走产物，再扣材料
            ItemStack out = inSlot.copy();
            if (!this.moveItemStackTo(out, PLAYER_START, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
            consumeInputs();
            refreshResult();
            return out;
        }

        if (index < INPUT_SLOTS) {
            if (!this.moveItemStackTo(inSlot, PLAYER_START, PLAYER_END, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveItemStackTo(inSlot, 0, INPUT_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (inSlot.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, inSlot);
        return inSlot.copy();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        this.container.stopOpen(player);
    }
}
