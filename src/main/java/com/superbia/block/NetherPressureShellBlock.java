package com.superbia.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 「下界高压锅」成形后的**不可见外壳**。
 *
 * <p>结构内部 26 格全部换成这种方块：</p>
 * <ul>
 *   <li>渲染形状为 {@link RenderShape#INVISIBLE} —— 没有任何几何，
 *       于是控制器上那个 -16~32 的 3×3×3 大模型不会被遮挡、也不会产生共面深度冲突；</li>
 *   <li>方块实体实现 {@link Container} 并把读写**全部代理到控制器**，
 *       因此顶部/侧面/底面的漏斗与管道都能直接工作。</li>
 * </ul>
 *
 * <p>生存模式挖它没有裂纹反馈（不可见方块本来就没有），但可以正常挖掉并解除成形。</p>
 */
public class NetherPressureShellBlock extends BaseEntityBlock {
    public static final com.mojang.serialization.MapCodec<NetherPressureShellBlock> CODEC =
            simpleCodec(NetherPressureShellBlock::new);

    public NetherPressureShellBlock(Properties properties) {
        super(properties);
    }

    public static Properties defaultProperties() {
        return Properties.of()
                .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY)
                .strength(3.0F, 3600.0F)
                .sound(net.minecraft.world.level.block.SoundType.METAL)
                .noOcclusion()
                .noLootTable();
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetherPressureShellBlockEntity(pos, state);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,
                                                                  BlockState state, Level level, BlockPos pos,
                                                                  Player player,
                                                                  net.minecraft.world.InteractionHand hand,
                                                                  BlockHitResult hit) {
        net.minecraft.world.ItemInteractionResult filled = tryFillLava(level, pos, player, stack);
        return filled != null ? filled
                : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            // Match the server's menu-open result so the client does not start using the held item.
            return InteractionResult.SUCCESS;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            NetherPressureCoreBlockEntity controller =
                    NetherPressureCoreBlockEntity.findController(serverLevel, pos);
            if (controller != null && controller.isFormed()) {
                player.openMenu(controller);
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            // 系统解除成形（把外壳换回原方块）时不能掉落，否则等于凭空刷材料
            if (!NetherPressureCoreBlockEntity.restoring) {
                dropOriginal(serverLevel, pos);
            }
            NetherPressureCoreBlockEntity.controllerOfShell(serverLevel, pos).ifPresent(core ->
                    NetherPressureCoreBlockEntity.unformFromBreak(serverLevel, core.getBlockPos()));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * 掉落这个外壳位置**原本的组成方块**（下界砖块 / 人造基岩）。
     *
     * <p>外壳本身没有战利品表，所以必须在被挖掉时手动补一次掉落，
     * 否则玩家会发现"结构方块挖了直接消失"。</p>
     */
    private static void dropOriginal(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        NetherPressureCoreBlockEntity controller = NetherPressureCoreBlockEntity.findController(level, pos);
        Block original = net.minecraft.world.level.block.Blocks.NETHER_BRICKS;
        if (controller != null) {
            BlockPos core = controller.getBlockPos();
            int dx = pos.getX() - core.getX();
            int dy = pos.getY() - core.getY();
            int dz = pos.getZ() - core.getZ();
            BlockState expected = CookerStructure.blockFor(CookerStructure.charAt(dx, dy, dz));
            if (expected != null) {
                original = expected.getBlock();
            }
        }
        Block.popResource(level, pos, new ItemStack(original.asItem()));
    }


    /** 手持岩浆桶右键：把 1000 mB 岩浆装进罐子，并换回空桶。 */
    private static net.minecraft.world.ItemInteractionResult tryFillLava(
            Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.ItemStack stack) {
        if (!stack.is(net.minecraft.world.item.Items.LAVA_BUCKET)) {
            return null;
        }
        if (level.isClientSide()) {
            return net.minecraft.world.ItemInteractionResult.SUCCESS;
        }
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        NetherPressureCoreBlockEntity be = NetherPressureCoreBlockEntity.findController(serverLevel, pos);
        if (be == null) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        net.neoforged.neoforge.fluids.capability.IFluidHandler tank =
                new com.superbia.block.CookerLavaTank(be);
        int accepted = tank.fill(new net.neoforged.neoforge.fluids.FluidStack(
                net.minecraft.world.level.material.Fluids.LAVA, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        if (accepted <= 0) {
            // 罐满：不消耗桶，也不要把岩浆桶的"放置岩浆"行为放出去
            return net.minecraft.world.ItemInteractionResult.SUCCESS;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            player.getInventory().placeItemBackInInventory(
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BUCKET));
        }
        level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_LAVA, net.minecraft.sounds.SoundSource.BLOCKS,
                1.0F, 1.0F);
        return net.minecraft.world.ItemInteractionResult.SUCCESS;
    }

    public static class NetherPressureShellBlockEntity extends BlockEntity implements Container {
        public NetherPressureShellBlockEntity(BlockPos pos, BlockState state) {
            super(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL_BE.get(), pos, state);
        }

        private NetherPressureCoreBlockEntity controller() {
            if (level == null || level.isClientSide()) {
                return null;
            }
            return NetherPressureCoreBlockEntity.findController(level, worldPosition);
        }

        @Override
        public int getContainerSize() {
            NetherPressureCoreBlockEntity be = controller();
            return be == null ? 0 : be.getContainerSize();
        }

        @Override
        public boolean isEmpty() {
            NetherPressureCoreBlockEntity be = controller();
            return be == null || be.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            NetherPressureCoreBlockEntity be = controller();
            return be == null ? ItemStack.EMPTY : be.getItem(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            NetherPressureCoreBlockEntity be = controller();
            return be == null ? ItemStack.EMPTY : be.removeItem(slot, amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            NetherPressureCoreBlockEntity be = controller();
            return be == null ? ItemStack.EMPTY : be.removeItemNoUpdate(slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            NetherPressureCoreBlockEntity be = controller();
            if (be != null) {
                be.setItem(slot, stack);
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            NetherPressureCoreBlockEntity be = controller();
            if (be != null) {
                be.clearContent();
            }
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            NetherPressureCoreBlockEntity be = controller();
            return be != null && be.canPlaceItem(slot, stack);
        }

        @Override
        public void setChanged() {
            NetherPressureCoreBlockEntity be = controller();
            if (be != null) {
                be.setChanged();
            }
        }
    }
}
