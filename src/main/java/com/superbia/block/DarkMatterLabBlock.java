package com.superbia.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * 暗物质实验室：凭空生产「人造暗物质」。
 *
 * 外观：四面为**紫色玻璃**（半透明），上下为深色金属框；
 * 舱内由 {@link com.superbia.client.DarkMatterLabRenderer} 渲染漂浮旋转的暗物质核心，
 * 并不断随机产生紫色的电弧粒子。
 */
public class DarkMatterLabBlock extends BaseEntityBlock {
    public static final MapCodec<DarkMatterLabBlock> CODEC = simpleCodec(DarkMatterLabBlock::new);

    public DarkMatterLabBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600.0F)
                                .lightLevel(state -> 15)           // 满亮度发光
                .noOcclusion()                     // 玻璃面不能遮挡相邻方块
                .sound(SoundType.METAL));          // 与铁块一致的音效
    }

    private DarkMatterLabBlock(BlockBehaviour.Properties properties) {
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
        return new DarkMatterLabBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof DarkMatterLabBlockEntity lab) {
                DarkMatterLabBlockEntity.serverTick(lvl, pos, st, lab);
            }
        };
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // 舱内少量电火花做点缀；主体闪电由 DarkMatterLabRenderer 用几何光带绘制，
        // 粒子只负责余烬感，不再用紫色烟雾（那会显得像一团雾）。
        if (random.nextInt(4) == 0) {
            double x = pos.getX() + 0.3 + random.nextDouble() * 0.4;
            double y = pos.getY() + 0.3 + random.nextDouble() * 0.4;
            double z = pos.getZ() + 0.3 + random.nextDouble() * 0.4;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!com.superbia.research.MachineAccess.check(player,
                com.superbia.research.ResearchGroups.MACHINE_LAB)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DarkMatterLabBlockEntity lab) {
            player.openMenu(lab);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof DarkMatterLabBlockEntity lab) {
            Containers.dropContents(level, pos, lab);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
