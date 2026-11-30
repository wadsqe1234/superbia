package com.superbia.block;

import com.superbia.ModItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * 傲慢凝聚器（压缩机）的方块实体。
 *
 * <h2>行为（按设计确认）</h2>
 * <ul>
 *   <li><b>放入即计数</b>：任何物品进入输入槽立刻被"消化"，每个物品让 {@link #progress} +1（瞬间生效）；</li>
 *   <li>进度达到 {@link #target()}（64000）时产出一个 {@code tiny_artificial_blackhole}，
 *       余数保留继续累积（一次投入超过 64000 会连续产出多份）；</li>
 *   <li>输入槽对漏斗/管道开放（顶面），输出槽只出不进（底面可抽）；</li>
 *   <li>过滤：任意物品都可以，**本模组自己的成品除外**（防止误吞珍品）。</li>
 * </ul>
 */
public class PrideCompressorBlockEntity extends BaseContainerBlockEntity implements ContainerData {

    /** 目标进度：目前 640（测试用），正式发布前改回更大的数值（曾设 64000）。 */
    /** 产出 1 份需要的物品数：从配置读取（改 superbia-common.toml 即可，无需改代码）。 */
    public static int target() {
        return com.superbia.SuperbiaConfig.compressorItemsPerOutput();
    }

    /** 槽位：0 = 输入，1 = 输出。 */
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int SIZE = 2;

    private static final int[] SLOTS_TOP = {SLOT_INPUT};
    private static final int[] SLOTS_BOTTOM = {SLOT_OUTPUT};
    private static final int[] SLOTS_SIDE = {SLOT_INPUT};

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    /** 当前累积进度（0..target()）。 */
    private int progress;

    public PrideCompressorBlockEntity(BlockPos pos, BlockState state) {
        this(com.superbia.ModBlocks.PRIDE_COMPRESSOR_BE.get(), pos, state);
    }

    protected PrideCompressorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 容器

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
        return Component.translatable("container.superbia.pride_matter_compressor");
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new com.superbia.menu.PrideCompressorMenu(windowId, inventory, this, this);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot != SLOT_INPUT || stack.isEmpty()) {
            return false;
        }
        return !isOwnProduct(stack);
    }

    /** 本模组自己的物品（成品）不允许被吞掉。 */
    public static boolean isOwnProduct(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && com.superbia.Superbia.MODID.equals(key.getNamespace());
    }

    /**
     * 放入即消化：写输入槽时把数量直接累加进进度并清空该槽（对漏斗与 GUI 都生效）。
     */
    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot == SLOT_INPUT && !stack.isEmpty() && !isOwnProduct(stack)) {
            int before = progress;
            addProgress(stack.getCount());
            items.set(SLOT_INPUT, ItemStack.EMPTY);
            setChanged();
            if (progress != before) {
                this.level.updateNeighbourForOutputSignal(getBlockPos(), getBlockState().getBlock());
            }
            return;
        }
        items.set(slot, stack);
        setChanged();
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot == SLOT_INPUT) {
            return ItemStack.EMPTY;   // 输入槽是"吞入式"，不可能取出
        }
        return super.removeItem(slot, amount);
    }

    // ------------------------------------------------------------------ 进度

    private void addProgress(int count) {
        if (count <= 0) {
            return;
        }
        long total = (long) progress + count;
        long produced = total / target();
        progress = (int) (total % target());
        for (long i = 0; i < produced; i++) {
            if (!tryProduceOutput()) {
                // 输出槽满：余下的产物以进度形式"欠着"，等玩家取走后再产出
                progress = (int) Math.min(target() - 1L, progress + target());
                break;
            }
        }
    }

    private boolean tryProduceOutput() {
        Item result = ModItems.TINY_BLACKHOLE.get();
        ItemStack out = items.get(SLOT_OUTPUT);
        if (out.isEmpty()) {
            items.set(SLOT_OUTPUT, new ItemStack(result));
            return true;
        }
        if (out.is(result) && out.getCount() < out.getMaxStackSize()) {
            out.grow(1);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ ContainerData（同步给 GUI）

    @Override
    public int getCount() {
        return 1;
    }

    @Override
    public int get(int index) {
        return progress;
    }

    @Override
    public void set(int index, int value) {
        this.progress = value;
    }

    // ------------------------------------------------------------------ 存档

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

    // ------------------------------------------------------------------ 漏斗侧向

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

    /** 供命令/调试读取。 */
    public int getProgress() {
        return progress;
    }

    /** 供命令/调试直接设置进度（仅开发环境使用）。 */
    public void setProgress(int value) {
        this.progress = Math.max(0, Math.min(target() - 1, value));
        setChanged();
    }

    /** 便于测试：直接推进 N 个物品。 */
    public void feed(int count) {
        addProgress(count);
        setChanged();
    }

    /** 是否为容器（给 stillValid 用）。 */
    public Container asContainer() {
        return this;
    }
}
