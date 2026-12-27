package com.superbia.block;

import com.mojang.serialization.MapCodec;
import com.superbia.storage.ReaderBindingService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Black Hole Information Reader: a 1/16-block thick, 14x14 px screen attached to any full solid
 * face. {@code FACING} is the outward normal of the screen and equals the clicked face of the
 * supporting block; the back of the plate therefore sits on the side opposite to {@code FACING}.
 *
 * <p>Target-26 adaptation: {@code FACING} is typed as the target {@link EnumProperty} (the old
 * {@code DirectionProperty} class no longer exists and {@link DirectionalBlock#FACING} is now an
 * {@code EnumProperty<Direction>}); {@code updateShape} uses the target parameter order
 * ({@code state, level, ticks, pos, directionToNeighbour, neighbourPos, neighbourState, random});
 * {@code useWithoutItem} returns the target {@link InteractionResult#SUCCESS}/{@link InteractionResult#CONSUME}
 * pair and reads the side through {@code level.isClientSide()}. The block properties come from the
 * registered {@link ReaderRegistrations} and map the old {@code noCollission()} to the target
 * {@code noCollision()}. Shapes, support-face placement, survival update and use behaviour are
 * unchanged. The old block had no {@code onRemove} drop or cleanup (its only drop is the normal
 * loot-table block item), so no removal hook is needed here.</p>
 */
public class BlackholeReaderBlock extends BaseEntityBlock {
    public static final MapCodec<BlackholeReaderBlock> CODEC = simpleCodec(BlackholeReaderBlock::new);
    public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;

    private static final VoxelShape SHAPE_UP = Block.box(1.0, 0.0, 1.0, 15.0, 1.0, 15.0);
    private static final VoxelShape SHAPE_DOWN = Block.box(1.0, 15.0, 1.0, 15.0, 16.0, 15.0);
    private static final VoxelShape SHAPE_NORTH = Block.box(1.0, 1.0, 15.0, 15.0, 15.0, 16.0);
    private static final VoxelShape SHAPE_SOUTH = Block.box(1.0, 1.0, 0.0, 15.0, 15.0, 1.0);
    private static final VoxelShape SHAPE_WEST = Block.box(15.0, 1.0, 1.0, 16.0, 15.0, 15.0);
    private static final VoxelShape SHAPE_EAST = Block.box(0.0, 1.0, 1.0, 1.0, 15.0, 15.0);

    public BlackholeReaderBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public static BlockBehaviour.Properties defaultProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(0.5F)
                .sound(SoundType.GLASS)
                // Old noCollission(): target noCollision() disables collisions and also occlusion.
                .noCollision()
                .noOcclusion();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlackholeReaderBlockEntity(pos, state);
    }

    /** Rendering/hit outline of the plate for a facing. The collision shape is always empty. */
    public static VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case UP -> SHAPE_UP;
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    private static boolean isFullSolidFace(BlockState supportState, BlockGetter level, BlockPos supportPos, Direction face) {
        if (supportState.isAir()) {
            return false;
        }
        return supportState.isFaceSturdy(level, supportPos, face)
                && Block.isFaceFull(supportState.getShape(level, supportPos), face);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        BlockPos target = context.getClickedPos();
        BlockPos supportPos = target.relative(face.getOpposite());
        BlockState supportState = context.getLevel().getBlockState(supportPos);
        if (!isFullSolidFace(supportState, context.getLevel(), supportPos, face)) {
            return null;
        }
        return this.defaultBlockState().setValue(FACING, face);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos supportPos = pos.relative(facing.getOpposite());
        return isFullSolidFace(level.getBlockState(supportPos), level, supportPos, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction directionToNeighbour, BlockPos neighbourPos, BlockState neighbourState,
                                     RandomSource random) {
        Direction facing = state.getValue(FACING);
        if (directionToNeighbour == facing.getOpposite() && !state.canSurvive(level, pos)) {
            // Returning air makes the level destroy this position with normal loot drops.
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, directionToNeighbour, neighbourPos, neighbourState, random);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof BlackholeReaderBlockEntity reader) {
            ReaderBindingService.openFromBlock(serverPlayer, reader);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }
}
