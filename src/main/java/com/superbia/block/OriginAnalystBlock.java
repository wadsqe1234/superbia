package com.superbia.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 本源解析器：把 64 个基础材料 + 1 个人造黑洞解析成对应的「核心」。
 *
 * 外观沿用工作台那种"工业仪器"感：深色金属 + 青金仪表光。
 */
public class OriginAnalystBlock extends BaseEntityBlock {
    public static final MapCodec<OriginAnalystBlock> CODEC = simpleCodec(OriginAnalystBlock::new);

    public OriginAnalystBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600.0F)
                                .lightLevel(state -> 8)
                .noOcclusion()                    // 四面玻璃，关闭遮挡
                .sound(SoundType.METAL));
    }

    private OriginAnalystBlock(BlockBehaviour.Properties properties) {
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
        return new OriginAnalystBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof OriginAnalystBlockEntity analyst) {
                OriginAnalystBlockEntity.serverTick(lvl, pos, st, analyst);
            }
        };
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // 极少量的电火花，表示"正在解析"
        if (random.nextInt(8) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 1.02,
                    pos.getZ() + 0.2 + random.nextDouble() * 0.6,
                    0.0, 0.02, 0.0);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!com.superbia.research.MachineAccess.check(player,
                com.superbia.research.ResearchGroups.MACHINE_ANALYST)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide && level.getBlockEntity(pos) instanceof OriginAnalystBlockEntity analyst) {
            player.openMenu(analyst);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof OriginAnalystBlockEntity analyst) {
            Containers.dropContents(level, pos, analyst);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
