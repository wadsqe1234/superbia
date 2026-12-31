package com.superbia.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;

/** Invisible formed-cooker shell; its block entity proxies all container operations to the core. */
public class NetherPressureShellBlock extends BaseEntityBlock {
    public static final MapCodec<NetherPressureShellBlock> CODEC = simpleCodec(NetherPressureShellBlock::new);

    public NetherPressureShellBlock(BlockBehaviour.Properties properties) { super(properties); }

    public static BlockBehaviour.Properties defaultProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3.0F, 3600.0F)
                .sound(SoundType.METAL).noOcclusion().noLootTable();
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return NetherPressureShellBlockEntity.create(pos, state); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            // Match the server's menu-open result so the client does not start using the held item.
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel) {
            NetherPressureCoreBlockEntity controller = NetherPressureCoreBlockEntity.findController(serverLevel, pos);
            if (controller != null && controller.isFormed()) {
                player.openMenu(controller);
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                           Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.LAVA_BUCKET)) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel)) return InteractionResult.PASS;
        NetherPressureCoreBlockEntity controller = NetherPressureCoreBlockEntity.findController(serverLevel, pos);
        if (controller == null) return InteractionResult.PASS;
        int accepted = controller.lavaStorage().fill(1000, true);
        if (accepted > 0) controller.setChanged();
        if (accepted <= 0) return InteractionResult.SUCCESS;
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            player.getInventory().placeItemBackInInventory(new ItemStack(Items.BUCKET));
        }
        serverLevel.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_LAVA, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        if (!NetherPressureCoreBlockEntity.restoring) {
            dropOriginal(level, pos);
            NetherPressureCoreBlockEntity.controllerOfShell(level, pos)
                    .ifPresent(core -> NetherPressureCoreBlockEntity.unformFromBreak(level, core.getBlockPos()));
        }
    }

    private static void dropOriginal(ServerLevel level, BlockPos pos) {
        NetherPressureCoreBlockEntity controller = NetherPressureCoreBlockEntity.findController(level, pos);
        Block original = net.minecraft.world.level.block.Blocks.NETHER_BRICKS;
        if (controller != null) {
            BlockPos core = controller.getBlockPos();
            BlockState expected = CookerStructure.blockFor(CookerStructure.charAt(
                    pos.getX() - core.getX(), pos.getY() - core.getY(), pos.getZ() - core.getZ()));
            if (expected != null) original = expected.getBlock();
        }
        Block.popResource(level, pos, new ItemStack(original.asItem()));
    }

    public static class NetherPressureShellBlockEntity extends BlockEntity implements Container {
        public NetherPressureShellBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

        public static NetherPressureShellBlockEntity create(BlockPos pos, BlockState state) {
            return new NetherPressureShellBlockEntity(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL_BE.get(), pos, state);
        }

        private NetherPressureCoreBlockEntity controller() {
            if (this.level == null || this.level.isClientSide()) return null;
            return NetherPressureCoreBlockEntity.findController(this.level, this.worldPosition);
        }

        @Override public int getContainerSize() { var be = controller(); return be == null ? 0 : be.getContainerSize(); }
        @Override public boolean isEmpty() { var be = controller(); return be == null || be.isEmpty(); }
        @Override public ItemStack getItem(int slot) { var be = controller(); return be == null ? ItemStack.EMPTY : be.getItem(slot); }
        @Override public ItemStack removeItem(int slot, int amount) { var be = controller(); return be == null ? ItemStack.EMPTY : be.removeItem(slot, amount); }
        @Override public ItemStack removeItemNoUpdate(int slot) { var be = controller(); return be == null ? ItemStack.EMPTY : be.removeItemNoUpdate(slot); }
        @Override public void setItem(int slot, ItemStack stack) { var be = controller(); if (be != null) be.setItem(slot, stack); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() { var be = controller(); if (be != null) be.clearContent(); }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { var be = controller(); return be != null && be.canPlaceItem(slot, stack); }
        @Override public void setChanged() { var be = controller(); if (be != null) be.setChanged(); }

        /**
         * This Container is only a proxy onto the core. Target's default preRemoveSideEffects drops
         * every Container BE's contents; doing that here would erase the shared core inventory when
         * a shell is broken. The shell block's own removal hook drops its original block and unforms.
         */
        @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {}
    }
}
