package com.superbia.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 下界高压锅核心（{@code nether_pressure_core}）—— 「下界高压锅」多方块结构的**控制器**。
 *
 * <h2>成形</h2>
 * 按 3×3×3 摆好结构后，对着**任意结构组成方块 Shift + 右键**触发检测
 * （见 {@link CookerStructure} 与 {@code event/CookerStructureHandler}）。
 * 不完整时动作栏提示「结构不完整」，完整时静默成形。
 *
 * <h2>使用</h2>
 * 只有**成形后**右键才会打开 GUI；未成形时右键没有任何效果。
 *
 * <h2>破坏</h2>
 * <ul>
 *   <li>破坏任意外壳 → 解除成形、结构还原，**进度与内部物品保留**；</li>
 *   <li>破坏核心本身 → 结构还原、进度清空、内部物品掉落。</li>
 * </ul>
 */
public class NetherPressureCoreBlock extends BaseEntityBlock {
    public static final MapCodec<NetherPressureCoreBlock> CODEC = simpleCodec(NetherPressureCoreBlock::new);

    /** 是否已经成形（成形后由客户端渲染器绘制大型模型）。 */
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    public NetherPressureCoreBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FORMED, false));
    }

    public static BlockBehaviour.Properties defaultProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GRAY)
                .strength(3.0F, 3600.0F)
                .sound(SoundType.METAL)
                .noOcclusion();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FORMED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // 成形后由控制器自身渲染 -16~32 的 3x3x3 大模型（外壳方块完全不可见），
        // 所以这里**必须**始终返回 MODEL；返回 INVISIBLE 会把大模型一起跳过。
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new NetherPressureCoreBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof NetherPressureCoreBlockEntity core) {
                if (lvl.isClientSide()) {
                    NetherPressureCoreBlockEntity.clientTick(lvl, pos, st, core);
                } else {
                    NetherPressureCoreBlockEntity.serverTick(lvl, pos, st, core);
                }
            }
        };
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack,
                                                                  BlockState state, Level level, BlockPos pos,
                                                                  Player player,
                                                                  net.minecraft.world.InteractionHand hand,
                                                                  BlockHitResult hitResult) {
        net.minecraft.world.ItemInteractionResult filled = tryFillLava(level, pos, player, stack);
        return filled != null ? filled
                : super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!com.superbia.research.MachineAccess.check(player,
                com.superbia.research.ResearchGroups.MACHINE_COOKER)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // 未成形：右键没有任何作用
        if (!state.getValue(FORMED)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof NetherPressureCoreBlockEntity be) {
            player.openMenu(be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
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

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (state.getValue(FORMED) && !level.isClientSide()) {
                // 核心被破坏：把外壳还原成结构方块（内部物品随后掉落、进度随方块实体消失）
                NetherPressureCoreBlockEntity.restoring = true;
                try {
                    CookerStructure.restore(level, pos);
                } finally {
                    NetherPressureCoreBlockEntity.restoring = false;
                }
            }
            if (level.getBlockEntity(pos) instanceof NetherPressureCoreBlockEntity be) {
                Containers.dropContents(level, pos, be);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
