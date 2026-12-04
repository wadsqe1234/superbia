package com.superbia.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

/**
 * 本源研究终端（{@code superbia:pride_research_console}）。
 *
 * <p>研发系统的入口方块。带水平朝向（{@link #FACING}）：**放置时屏幕朝向玩家**，
 * 这样无论从哪个方向放，玩家看到的总是一块"正对着自己的屏幕 + 近侧的键盘"。</p>
 *
 * <p>交互界面（研发树）在研发系统的下一阶段接入，目前只有方块本体与外观。</p>
 */
public class PrideResearchConsoleBlock extends HorizontalDirectionalBlock {
    /** 朝向：屏幕（正面）指向的方向。 */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public static final com.mojang.serialization.MapCodec<PrideResearchConsoleBlock> CODEC =
            simpleCodec(PrideResearchConsoleBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    public PrideResearchConsoleBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600.0F)
                .sound(SoundType.METAL)
                .lightLevel(state -> 7));       // 屏幕微光
    }

    private PrideResearchConsoleBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** 放置时让屏幕朝向玩家：正面 = 玩家所在的一侧。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(
            BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.phys.BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            com.superbia.research.OpenResearchPayload.send(serverPlayer);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
