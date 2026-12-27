package com.superbia.block;

import com.mojang.serialization.MapCodec;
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
 * (handled through {@link StorageManager#onArrayBroken} from
 * {@link DriveArrayBlockEntity#preRemoveSideEffects}).</p>
 *
 * <p>Target-26 adaptation: the block is constructed from the registration lambda's
 * {@link BlockBehaviour.Properties}; {@code useWithoutItem} returns the target
 * {@link InteractionResult#SUCCESS}/{@link InteractionResult#CONSUME} pair. The old
 * {@code Block#onRemove} hook no longer exists on target, so the removal drop lives in the block
 * entity's {@code preRemoveSideEffects}, which still runs before the entity is removed and is the
 * only hook that can still reach {@code onArrayBroken} with the live block entity.</p>
 */
public class ArtificialBlackholeDriveArrayBlock extends BaseEntityBlock {
    public static final MapCodec<ArtificialBlackholeDriveArrayBlock> CODEC =
            simpleCodec(ArtificialBlackholeDriveArrayBlock::new);

    /** Properties used when the block is constructed outside the registry lambda. */
    public static BlockBehaviour.Properties defaultProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .strength(3.0F, 3600000.0F)
                .sound(SoundType.METAL)
                .noLootTable();
    }

    public ArtificialBlackholeDriveArrayBlock(BlockBehaviour.Properties properties) {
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
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, DriveArrayRegistrations.BLOCK_ENTITY.get(),
                DriveArrayBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be) {
            player.openMenu(be);
            StorageBayService.sendBayInfo(serverPlayer, be);
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && placer instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be) {
            StorageManager.get(level.getServer()).onArrayPlaced(serverPlayer, be, stack);
        }
        // Always strip the transport components (creative mode included) so one stack cannot place twice.
        stack.remove(ModDataComponents.ARRAY_DRIVES.get());
        stack.remove(ModDataComponents.ARRAY_CHANNEL.get());
        stack.remove(ModDataComponents.ARRAY_CHANNEL_NAME.get());
    }

    // The old Block#onRemove drop is implemented by DriveArrayBlockEntity#preRemoveSideEffects.
}
