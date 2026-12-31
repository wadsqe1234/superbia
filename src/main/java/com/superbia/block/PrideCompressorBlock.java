package com.superbia.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 傲慢凝聚器（压缩机）：把任意物品"吞"进进度条，默认 2560 个换 1 个微型人造黑洞。
 *
 * 与傲慢工坊同构：{@link BaseEntityBlock} + 自带方块实体与菜单。
 */
public class PrideCompressorBlock extends BaseEntityBlock {
    public static final MapCodec<PrideCompressorBlock> CODEC = simpleCodec(PrideCompressorBlock::new);

    public PrideCompressorBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PrideCompressorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof PrideCompressorBlockEntity compressor) {
                PrideCompressorBlockEntity.serverTick(lvl, pos, st, compressor);
            }
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PrideCompressorBlockEntity be) {
            player.openMenu(be);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    // Target BaseContainerBlockEntity drops Container contents through preRemoveSideEffects.
}
