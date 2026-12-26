package com.superbia.block;

import com.superbia.menu.NetherPressureCoreMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Concrete target pressure-cooker block entity. Registration supplies its BlockEntityType;
 * the containing block/type factories remain to be wired together with the port/shell blocks.
 */
public final class NetherPressureCoreBlockEntity extends CookerCoreBlockEntity {
    public NetherPressureCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static NetherPressureCoreBlockEntity create(BlockPos pos, BlockState state) {
        return new NetherPressureCoreBlockEntity(com.superbia.ModBlocks.NETHER_PRESSURE_CORE_BE.get(), pos, state);
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new NetherPressureCoreMenu(windowId, inventory, this, this);
    }
}
