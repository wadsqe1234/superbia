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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 本源解析器的方块实体。
 *
 * <h2>运行机制（与物质凝聚器类似，但限定材料）</h2>
 * <ol>
 *   <li>每 tick 从**材料槽**吞掉 1 个物品，`progress` +1；材料必须是九种之一；</li>
 *   <li>`progress` 达到目标（默认 64）后**停产**，此时必须往**黑洞槽**放入 1 个人造黑洞；</li>
 *   <li>黑洞在出产时**被消耗**，产出对应核心，`progress` 归零；</li>
 *   <li>产出槽满时不会消耗黑洞，也不会产出（进度保留）。</li>
 * </ol>
 *
 * 材料与核心的对应关系见 {@link #CONVERSIONS}。
 */
public class OriginAnalystBlockEntity extends BaseContainerBlockEntity implements ContainerData {

    public static final int SLOT_INPUT = 0;
    public static final int SLOT_CATALYST = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SIZE = 3;

    /** 材料 → 产物。顺序同时用作"配方编号"，会同步给 GUI。 */
    public static final Item[][] CONVERSIONS = {
            {Items.COPPER_INGOT, ModItems.PRIDE_COPPER_CORE.get()},
            {Items.IRON_INGOT, ModItems.PRIDE_IRON_CORE.get()},
            {Items.GOLD_INGOT, ModItems.PRIDE_GOLD_CORE.get()},
            {Items.DIAMOND, ModItems.PRIDE_DIAMOND_CORE.get()},
            {Items.EMERALD, ModItems.PRIDE_EMERALD_CORE.get()},
            {Items.NETHERITE_INGOT, ModItems.PRIDE_NETHERITE_CORE.get()},
            {Items.COAL, ModItems.PRIDE_COAL_CORE.get()},
            {Items.REDSTONE, ModItems.PRIDE_REDSTONE_CORE.get()},
            {Items.LAPIS_LAZULI, ModItems.PRIDE_LAPIS_CORE.get()},
    };

    private static final int[] SLOTS_TOP = {SLOT_INPUT, SLOT_CATALYST};
    private static final int[] SLOTS_BOTTOM = {SLOT_OUTPUT};
    private static final int[] SLOTS_SIDE = {SLOT_INPUT, SLOT_CATALYST};

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    /** 已累积的份数（0..target）。 */
    private int progress;

    /** 当前正在加工的材料对应的配方编号；-1 表示尚未开始。 */
    private int recipeIndex = -1;

    public OriginAnalystBlockEntity(BlockPos pos, BlockState state) {
        super(com.superbia.ModBlocks.ORIGIN_ANALYST_BE.get(), pos, state);
    }

    // ------------------------------------------------------------ 数据

    public static int target() {
        return com.superbia.SuperbiaConfig.originAnalystItemsPerCore();
    }

    /** 该物品对应的配方编号；不是九种材料之一则返回 -1。 */
    public static int indexOfMaterial(Item item) {
        for (int i = 0; i < CONVERSIONS.length; i++) {
            if (CONVERSIONS[i][0] == item) {
                return i;
            }
        }
        return -1;
    }

    /** 当前会产出的核心；还没开始加工时返回空。 */
    public ItemStack currentResult() {
        if (recipeIndex < 0) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(CONVERSIONS[recipeIndex][1]);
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
        return Component.translatable("container.superbia.pride_origin_analyst");
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new com.superbia.menu.OriginAnalystMenu(windowId, inventory, this, this);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_INPUT -> {
                int idx = indexOfMaterial(stack.getItem());
                // 已经开始加工后，只接受同一种材料
                yield idx >= 0 && (recipeIndex < 0 || recipeIndex == idx);
            }
            case SLOT_CATALYST -> stack.is(ModItems.TINY_BLACKHOLE.get()) && stack.getCount() <= 1;
            default -> false;
        };
    }

    // ------------------------------------------------------------ 每 tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, OriginAnalystBlockEntity be) {
        be.tickServer(level, pos);
    }

    private void tickServer(Level level, BlockPos pos) {
        int target = target();

        // 1) 还未攒够：继续吞材料
        if (progress < target) {
            ItemStack input = items.get(SLOT_INPUT);
            if (!input.isEmpty()) {
                int idx = indexOfMaterial(input.getItem());
                if (idx >= 0 && (recipeIndex < 0 || recipeIndex == idx)) {
                    if (recipeIndex < 0) {
                        recipeIndex = idx;
                    }
                    input.shrink(1);
                    if (input.isEmpty()) {
                        items.set(SLOT_INPUT, ItemStack.EMPTY);
                    }
                    progress++;
                    setChanged();
                }
            }
            if (progress < target) {
                return;
            }
            level.updateNeighbourForOutputSignal(pos, getBlockState().getBlock());
        }

        // 2) 攒够了：需要黑洞才能出产
        ItemStack catalyst = items.get(SLOT_CATALYST);
        if (catalyst.isEmpty() || !catalyst.is(ModItems.TINY_BLACKHOLE.get())) {
            return;
        }
        if (!canAcceptOutput()) {
            return;
        }

        catalyst.shrink(1);
        if (catalyst.isEmpty()) {
            items.set(SLOT_CATALYST, ItemStack.EMPTY);
        }
        produce();
        progress = 0;
        recipeIndex = -1;
        setChanged();
        level.updateNeighbourForOutputSignal(pos, getBlockState().getBlock());
    }

    private boolean canAcceptOutput() {
        ItemStack result = currentResult();
        if (result.isEmpty()) {
            return false;
        }
        ItemStack out = items.get(SLOT_OUTPUT);
        if (out.isEmpty()) {
            return true;
        }
        return out.is(result.getItem()) && out.getCount() < out.getMaxStackSize();
    }

    private void produce() {
        ItemStack result = currentResult();
        ItemStack out = items.get(SLOT_OUTPUT);
        if (out.isEmpty()) {
            items.set(SLOT_OUTPUT, result);
        } else {
            out.grow(1);
        }
    }

    // ------------------------------------------------------------ GUI 同步：进度 / 目标 / 配方号(+1)

    @Override
    public int getCount() {
        return 3;
    }

    @Override
    public int get(int index) {
        return switch (index) {
            case 0 -> progress;
            case 1 -> target();
            default -> recipeIndex + 1;
        };
    }

    @Override
    public void set(int index, int value) {
        if (index == 0) {
            progress = value;
        } else if (index == 2) {
            recipeIndex = value - 1;
        }
    }

    // ------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Progress", progress);
        tag.putInt("RecipeIndex", recipeIndex);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        progress = tag.getInt("Progress");
        recipeIndex = tag.getInt("RecipeIndex");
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
