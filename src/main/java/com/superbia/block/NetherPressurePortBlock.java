package com.superbia.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 「下界高压锅」多方块结构的**接口方块**（端口）。
 *
 * <p>成形时会在结构的 6 个面中心各放置一个端口：</p>
 * <ul>
 *   <li>顶部 1 个、四个侧面各 1 个 —— 输入（漏斗/管道往这里塞原料）；</li>
 *   <li>底部 1 个 —— 输出（漏斗/管道从这里抽产物）。</li>
 * </ul>
 *
 * <p>端口**有可见外观**（灰金属小核心造型），因此挖掘时能看到裂纹与破坏反馈；
 * 它的方块实体把物品读写全部代理到结构中心的控制器。</p>
 */
public class NetherPressurePortBlock extends BaseEntityBlock {
    public static final com.mojang.serialization.MapCodec<NetherPressurePortBlock> CODEC =
            simpleCodec(NetherPressurePortBlock::new);

    public NetherPressurePortBlock(Properties properties) {
        super(properties);
    }

    public static Properties defaultProperties() {
        return Properties.of()
                .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY)
                .strength(3.0F, 3600.0F)          // 末地石硬度 / 高抗爆
                .sound(net.minecraft.world.level.block.SoundType.METAL)
                .noOcclusion();
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetherPressurePortBlockEntity(pos, state);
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
                                               Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            // Client-side prediction must consume the click here; otherwise Minecraft falls through
            // to the held item (shield/bow/etc.) while the server opens the controller menu.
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

    /** 破坏端口 → 解除成形并还原结构（进度与内部物品保留）。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            NetherPressureCoreBlockEntity.unformFromPort(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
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

    public static class NetherPressurePortBlockEntity extends BlockEntity implements Container {
        public NetherPressurePortBlockEntity(BlockPos pos, BlockState state) {
            super(com.superbia.ModBlocks.NETHER_PRESSURE_PORT_BE.get(), pos, state);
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
