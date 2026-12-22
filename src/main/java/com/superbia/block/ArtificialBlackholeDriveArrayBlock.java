package com.superbia.block;

import com.mojang.serialization.MapCodec;
import com.superbia.ModBlocks;
import com.superbia.ModDataComponents;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Artificial Black Hole Drive Array: a solid machine block holding up to ten drives.
 *
 * <p>Hardness 3.0 (same as the other machines), explosion resistance 3,600,000 (same as bedrock);
 * wither/dragon immunity and pickaxe mining speed come from the vanilla block tags.
 * Breaking it drops exactly one array item carrying its installed drives and channel binding
 * (handled here through {@link StorageManager#onArrayBroken}); the block loot table has no pools.</p>
 */
public class ArtificialBlackholeDriveArrayBlock extends BaseEntityBlock {
    public static final MapCodec<ArtificialBlackholeDriveArrayBlock> CODEC =
            simpleCodec(ArtificialBlackholeDriveArrayBlock::new);

    public ArtificialBlackholeDriveArrayBlock() {
        this(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600000.0F)
                .sound(SoundType.METAL));
    }

    private ArtificialBlackholeDriveArrayBlock(BlockBehaviour.Properties properties) {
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
        return new DriveArrayBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModBlocks.ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY_BE.get(),
                DriveArrayBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be) {
            player.openMenu(be);
            StorageBayService.sendBayInfo(serverPlayer, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be) {
            StorageManager.get(level.getServer()).onArrayPlaced(serverPlayer, be, stack);
        }
        // Always strip the transport components (creative mode included) so one stack cannot place twice.
        stack.remove(ModDataComponents.ARRAY_DRIVES.get());
        stack.remove(ModDataComponents.ARRAY_CHANNEL.get());
        stack.remove(ModDataComponents.ARRAY_CHANNEL_NAME.get());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !movedByPiston && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be) {
            ItemStack drop = StorageManager.get(level.getServer()).onArrayBroken(be);
            if (!drop.isEmpty()) {
                popResource(level, pos, drop);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
