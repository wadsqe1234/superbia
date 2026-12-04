package com.superbia.block;

import com.superbia.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 暗物质实验室的方块实体。
 *
 * <h2>行为</h2>
 * <ul>
 *   <li>凭空生产「人造暗物质」：基础 {@link #baseTicks()}=1200 tick / 份；</li>
 *   <li>输入槽只能放 **1 个人造黑洞**（催化剂，不消耗）→ 生产时间减半（{@link #fastTicks()}=600）；</li>
 *   <li>产出进入输出槽，可被漏斗/管道从**底面**抽出；</li>
 *   <li>进度通过 {@link ContainerData} 同步给 GUI，界面显示"下一次还需多久"。</li>
 * </ul>
 */
public class DarkMatterLabBlockEntity extends BaseContainerBlockEntity implements ContainerData {

    /** 无催化剂时每份 tick（配置驱动）。 */
    public static int baseTicks() {
        return com.superbia.SuperbiaConfig.labBaseTicks();
    }
    /** 装黑洞后每份 tick（配置驱动）。 */
    public static int fastTicks() {
        return com.superbia.SuperbiaConfig.labFastTicks();
    }

    public static final int SLOT_CATALYST = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SIZE = 2;

    private static final int[] SLOTS_TOP = {SLOT_CATALYST};
    private static final int[] SLOTS_BOTTOM = {SLOT_OUTPUT};
    private static final int[] SLOTS_SIDE = {SLOT_CATALYST};

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    /** 当前周期已累积的 tick。 */
    private int progress;

    public DarkMatterLabBlockEntity(BlockPos pos, BlockState state) {
        super(com.superbia.ModBlocks.DARK_MATTER_LAB_BE.get(), pos, state);
    }

    // ------------------------------------------------------------ 容器

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.superbia.dark_matter_lab");
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new com.superbia.menu.DarkMatterLabMenu(windowId, inventory, this, this);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == SLOT_CATALYST) {
            return stack.is(ModItems.TINY_BLACKHOLE.get()) && stack.getCount() <= 1;
        }
        return false;
    }

    /** 是否装了催化剂（黑洞）。 */
    public boolean hasCatalyst() {
        return items.get(SLOT_CATALYST).is(ModItems.TINY_BLACKHOLE.get());
    }

    /** 当前周期需要的总 tick。 */
    public int targetTicks() {
        return baseTicks();
    }

    // ------------------------------------------------------------ 每 tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, DarkMatterLabBlockEntity be) {
        be.tickServer();
    }

    private void tickServer() {
        // 没有黑洞就不工作（不再凭空生产）
        if (!hasCatalyst()) {
            if (progress != 0) {
                progress = 0;
                setChanged();
            }
            return;
        }
        int target = targetTicks();
        if (progress >= target) {
            if (tryProduce()) {
                progress = 0;
                setChanged();
            }
            return;
        }
        progress++;
        if (progress >= target) {
            if (tryProduce()) {
                progress = 0;
            }
            setChanged();
        }
    }

    private boolean tryProduce() {
        ItemStack out = items.get(SLOT_OUTPUT);
        ItemStack result = new ItemStack(ModItems.ARTIFICIAL_DARK_MATTER.get());
        if (out.isEmpty()) {
            items.set(SLOT_OUTPUT, result);
            return true;
        }
        if (out.is(result.getItem()) && out.getCount() < out.getMaxStackSize()) {
            out.grow(1);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------ GUI 数据：进度 + 总量

    @Override
    public int getCount() {
        return 2;
    }

    @Override
    public int get(int index) {
        return index == 0 ? progress : targetTicks();
    }

    @Override
    public void set(int index, int value) {
        if (index == 0) {
            progress = value;
        }
    }

    // ------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        progress = tag.getInt("Progress");
    }

    public int[] getSlotsForSide(net.minecraft.core.Direction side) {
        if (side == null) {
            return SLOTS_SIDE;
        }
        return switch (side) {
            case UP -> SLOTS_TOP;
            case DOWN -> SLOTS_BOTTOM;
            default -> SLOTS_SIDE;
        };
    }
}
