package com.superbia.block;

import com.mojang.serialization.MapCodec;
import com.superbia.ModBlocks;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Black Hole Interface: a barrel-shaped cold-steel block with a 27-slot buffer. Right-click opens the
 * configuration screen; breaking it drops the buffered items and (through the loot table) itself.
 */
public class BlackholeInterfaceBlock extends BaseEntityBlock {
    public static final MapCodec<BlackholeInterfaceBlock> CODEC = simpleCodec(BlackholeInterfaceBlock::new);

    public BlackholeInterfaceBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(2.5F)
                .sound(SoundType.METAL));
    }

    private BlackholeInterfaceBlock(BlockBehaviour.Properties properties) {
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
        return new BlackholeInterfaceBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE_BE.get(),
                BlackholeInterfaceBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity be) {
            player.openMenu(be);
            StorageInterfaceService.sendInfo(serverPlayer, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity be) {
            be.owner = serverPlayer.getUUID();
            be.setChanged();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !movedByPiston && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity be
                && level instanceof ServerLevel serverLevel) {
            be.dropAllItems(serverLevel);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
