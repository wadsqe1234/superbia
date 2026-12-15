package com.superbia.block;

import com.superbia.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 下界高压锅核心的方块实体 —— 同时也是多方块结构的状态持有者。
 *
 * <h2>槽位</h2>
 * 0 催化剂（远古记忆核心，1 个、不消耗）/ 1 原料（下界岩+1、玄武岩+2、黑石+4）/ 2 产出。
 *
 * <h2>多方块</h2>
 * 成形后外壳方块会把物品读写代理到这里，因此顶部/侧面的漏斗与管道就是往这里输入，
 * 底部抽出的是产出槽。
 */
public class NetherPressureCoreBlockEntity extends BaseContainerBlockEntity implements ContainerData {

    public static final int SLOT_CATALYST = 0;
    public static final int SLOT_INPUT = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SIZE = 3;

    /** 满压力值。 */
    public static final int TARGET = 64;

    private static final int[] SLOTS_TOP = {SLOT_CATALYST, SLOT_INPUT};
    private static final int[] SLOTS_BOTTOM = {SLOT_OUTPUT};
    private static final int[] SLOTS_SIDE = {SLOT_CATALYST, SLOT_INPUT};

    /** 结构还原期间为 true：避免"外壳被替换 → 再次触发解除成形"的递归。 */
    public static boolean restoring;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int progress;
    private boolean formed;
    /** 岩浆储量（mB），上限 {@link CookerLavaTank#CAPACITY}。 */
    private int lava;

    public int getLava() {
        return lava;
    }

    public void setLava(int value) {
        this.lava = Math.max(0, Math.min(CookerLavaTank.CAPACITY, value));
        setChanged();
    }

    public NetherPressureCoreBlockEntity(BlockPos pos, BlockState state) {
        super(com.superbia.ModBlocks.NETHER_PRESSURE_CORE_BE.get(), pos, state);
        this.formed = state.hasProperty(NetherPressureCoreBlock.FORMED)
                && state.getValue(NetherPressureCoreBlock.FORMED);
    }

    public boolean isFormed() {
        return formed;
    }

    // ------------------------------------------------------------------ 原料压力

    public static int pointsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(Items.NETHERRACK)) {
            return 1;
        }
        if (stack.is(Items.BASALT) || stack.is(Items.SMOOTH_BASALT)) {
            return 2;
        }
        if (stack.is(Items.BLACKSTONE)) {
            return 4;
        }
        return 0;
    }

    public boolean hasCatalyst() {
        return items.get(SLOT_CATALYST).is(net.minecraft.world.item.Items.ANCIENT_DEBRIS);
    }

    public int getProgress() {
        return progress;
    }

    // ------------------------------------------------------------------ 多方块：成形 / 解除

    /** 从任意位置反查控制器（外壳与结构方块都靠它找到核心）。 */
    public static NetherPressureCoreBlockEntity findController(Level level, BlockPos from) {
        if (level == null) {
            return null;
        }
        NetherPressureCoreBlockEntity fallback = null;
        for (BlockPos candidate : CookerStructure.candidateCores(from)) {
            if (!level.getBlockState(candidate).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())) {
                continue;
            }
            if (level.getBlockEntity(candidate) instanceof NetherPressureCoreBlockEntity be) {
                if (be.isFormed()) {
                    return be;
                }
                fallback = be;
            }
        }
        return fallback;
    }

    /** 检测并成形；返回是否成功（只负责结果，不负责提示）。 */
    public static boolean tryForm(ServerLevel level, BlockPos core) {
        if (!level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())) {
            return false;
        }
        if (!(level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be)) {
            return false;
        }
        if (be.formed) {
            return true;
        }
        if (!CookerStructure.isComplete(level, core)) {
            return false;
        }

        // 除核心外的 26 个位置全部换成不可见外壳（无几何、代理物品栏），
        // 这样控制器上的 -16~32 大模型就是唯一可见的几何。
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    level.setBlock(core.offset(dx, dy, dz),
                            com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get().defaultBlockState(), 3);
                }
            }
        }

        level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, true), 3);
        be.formed = true;
        be.setChanged();
        return true;
    }

    /** 从外壳位置找到控制器（供外壳 onRemove 使用）。 */
    public static java.util.Optional<NetherPressureCoreBlockEntity> controllerOfShell(
            ServerLevel level, BlockPos pos) {
        NetherPressureCoreBlockEntity be = findController(level, pos);
        return be != null && be.isFormed() ? java.util.Optional.of(be) : java.util.Optional.empty();
    }

    /** 把外壳与端口全部还原成原本的 N/B 方块（核心位置除外）。 */
    private static void restoreAll(ServerLevel level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    BlockPos pos = core.offset(dx, dy, dz);
                    BlockState actual = level.getBlockState(pos);
                    if (actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_PORT.get())
                            || actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get())) {
                        BlockState original = CookerStructure.blockFor(CookerStructure.charAt(dx, dy, dz));
                        if (original != null) {
                            level.setBlock(pos, original, 3);
                        }
                    }
                }
            }
        }
    }

    /** 结构仍然完整（端口位置允许是端口方块）。 */
    private static boolean structurallyIntact(ServerLevel level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    char c = CookerStructure.charAt(dx, dy, dz);
                    if (c == 'C') {
                        continue;
                    }
                    BlockPos pos = core.offset(dx, dy, dz);
                    BlockState actual = level.getBlockState(pos);
                    if (actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get())
                            || actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_PORT.get())) {
                        continue;                       // 成形外壳（或旧端口）
                    }
                    BlockState expected = CookerStructure.blockFor(c);
                    if (expected == null || !actual.is(expected.getBlock())) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * 玩家挖掉结构方块后解除成形：**不还原方块**（玩家挖掉的那块就保持空着），
     * 只把端口换回原方块，进度与内部物品保留。
     */
    public static void unformFromBreak(ServerLevel level, BlockPos core) {
        if (restoring) {
            return;
        }
        restoring = true;
        try {
            restoreAll(level, core);
            if (level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())
                    && level.getBlockState(core).getValue(NetherPressureCoreBlock.FORMED)) {
                level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, false), 3);
            }
        } finally {
            restoring = false;
        }
        if (level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be) {
            be.formed = false;
            be.setChanged();
        }
    }

    /** 解除成形：结构还原成 N/B，进度与内部物品保留。 */
    public static void unform(ServerLevel level, BlockPos core) {
        if (restoring) {
            return;
        }
        restoring = true;
        try {
            unform0(level, core);
        } finally {
            restoring = false;
        }
    }

    private static void unform0(ServerLevel level, BlockPos core) {
        if (level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())
                && level.getBlockState(core).hasProperty(NetherPressureCoreBlock.FORMED)
                && level.getBlockState(core).getValue(NetherPressureCoreBlock.FORMED)) {
            restoreAll(level, core);
            level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, false), 3);
        }
        if (level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be) {
            be.formed = false;
            be.setChanged();
        }
    }

    /** 端口被破坏时调用：找到控制器并解除成形。 */
    public static void unformFromPort(ServerLevel level, BlockPos portPos) {
        if (restoring) {
            return;
        }
        NetherPressureCoreBlockEntity controller = findController(level, portPos);
        if (controller != null && controller.formed) {
            unform(level, controller.getBlockPos());
        }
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
        return Component.translatable("container.superbia.nether_pressure_core");
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new com.superbia.menu.NetherPressureCoreMenu(windowId, inventory, this, this);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_CATALYST -> stack.is(net.minecraft.world.item.Items.ANCIENT_DEBRIS);
            case SLOT_INPUT -> pointsOf(stack) > 0;
            default -> false;
        };
    }

    // ------------------------------------------------------------------ 运行

    public static void serverTick(Level level, BlockPos pos, BlockState state, NetherPressureCoreBlockEntity be) {
        if (!be.formed) {
            return;
        }
        // 每 20 tick 校验一次结构：玩家挖掉任意结构方块后自动解除成形（不还原、不吞物品）
        if (level instanceof ServerLevel serverLevel && level.getGameTime() % 20 == 0
                && !structurallyIntact(serverLevel, pos)) {
            unformFromBreak(serverLevel, pos);
            return;
        }
        ItemStack input = be.items.get(SLOT_INPUT);
        if (input.isEmpty() || !be.hasCatalyst()) {
            return;
        }
        int points = pointsOf(input);
        if (points <= 0) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < 16 && !input.isEmpty() && be.progress < TARGET; i++) {
            input.shrink(1);
            be.progress += points;
            changed = true;
            if (be.progress >= TARGET) {
                if (be.tryProduce()) {
                    be.progress -= TARGET;
                } else {
                    be.progress = TARGET;      // 产出槽满：等待抽取
                    break;
                }
            }
        }
        if (input.isEmpty()) {
            be.items.set(SLOT_INPUT, ItemStack.EMPTY);
        }
        if (changed) {
            be.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    /** 成形后的气泡特效（客户端）。 */
    public static void clientTick(Level level, BlockPos pos, BlockState state, NetherPressureCoreBlockEntity be) {
        if (!be.formed || level.random.nextInt(3) != 0) {
            return;
        }
        var random = level.random;
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.6;
        double y = pos.getY() + random.nextDouble() * 2.6 - 1.0;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 2.6;
        // 岩浆粒子 + 烟粒子：都使用原版标准贴图，避免某些资源包下出现"无贴图"的紫黑方块
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.LAVA, x, y, z, 0.0, 0.0, 0.0);
        } else {
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z,
                    0.0, 0.02 + random.nextDouble() * 0.02, 0.0);
        }
    }

    private boolean tryProduce() {
        // 岩浆不足 100 mB 时无法产出（压力会停在 64 等待）
        if (lava < CookerLavaTank.COST_PER_OUTPUT) {
            return false;
        }
        ItemStack out = items.get(SLOT_OUTPUT);
        if (out.isEmpty()) {
            items.set(SLOT_OUTPUT, new ItemStack(Items.ANCIENT_DEBRIS));
            setLava(lava - CookerLavaTank.COST_PER_OUTPUT);
            return true;
        }
        if (out.is(Items.ANCIENT_DEBRIS) && out.getCount() < out.getMaxStackSize()) {
            out.grow(1);
            setLava(lava - CookerLavaTank.COST_PER_OUTPUT);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ ContainerData

    @Override
    public int getCount() {
        return 4;
    }

    @Override
    public int get(int index) {
        return switch (index) {
            case 0 -> progress;
            case 1 -> hasCatalyst() ? 1 : 0;
            case 2 -> formed ? 1 : 0;
            default -> lava;
        };
    }

    @Override
    public void set(int index, int value) {
        if (index == 0) {
            this.progress = value;
        }
    }

    // ------------------------------------------------------------------ 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Pressure", progress);
        tag.putBoolean("Formed", formed);
        tag.putInt("Lava", lava);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        progress = tag.getInt("Pressure");
        formed = tag.getBoolean("Formed");
        lava = tag.getInt("Lava");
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
}
