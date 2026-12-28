package com.superbia.block;

import com.superbia.ModBlocks;
import com.superbia.ModRecipes;
import com.superbia.menu.PrideCraftingTableMenu;
import com.superbia.recipe.PrideCraftingTableRecipeInput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 傲慢工坊的方块实体：81 个输入格 + 1 个结果格。
 *
 * 结果槽是"算出来的"，不参与玩家放入（Slot.mayPlace 返回 false），所以这里额外提供
 * {@link #refreshResult()}：由菜单在点击后调用，服务端求解配方并写回结果格。
 */
public class PrideCraftingTableBlockEntity extends BaseContainerBlockEntity {
    public static final int SIZE = PrideCraftingTableMenu.CONTAINER_SLOTS;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);


    /** 防递归：写结果格会触发 setChanged → 菜单 slotsChanged → 再次求解。 */
    private boolean refreshing;

    public PrideCraftingTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PRIDE_CRAFTING_TABLE_BE.get(), pos, state);
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.superbia.pride_crafting_table");
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new PrideCraftingTableMenu(windowId, inventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, this.items, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, this.items, registries);
    }

    /**
     * 重新求解配方并写回结果格。只在服务端执行；客户端拿到的是同步下来的槽位内容。
     */

    public void refreshResult() {
        Level level = this.level;
        if (refreshing || level == null || level.isClientSide) {
            return;
        }
        refreshing = true;
        try {
            ItemStack[] grid = new ItemStack[PrideCraftingTableMenu.INPUT_SLOTS];
            for (int i = 0; i < grid.length; i++) {
                grid[i] = this.items.get(i);
            }
            PrideCraftingTableRecipeInput input = new PrideCraftingTableRecipeInput(grid);
            // Shaped recipes keep precedence for backwards compatibility; shapeless is queried only
            // when no shaped recipe matches. Both consume exactly one item from every non-empty slot.
            var shaped = level.getRecipeManager().getRecipeFor(ModRecipes.prideForgeType(), input, level);
            ItemStack computed;
            if (shaped.isPresent()) {
                computed = shaped.get().value().assemble(input, level.registryAccess());
            } else {
                computed = level.getRecipeManager()
                        .getRecipeFor(ModRecipes.prideForgeShapelessType(), input, level)
                        .map(holder -> holder.value().assemble(input, level.registryAccess()))
                        .orElse(ItemStack.EMPTY);
            }

            ItemStack current = this.items.get(PrideCraftingTableMenu.RESULT_SLOT);
            if (!ItemStack.matches(current, computed)) {
                this.items.set(PrideCraftingTableMenu.RESULT_SLOT, computed);
                this.setChanged();
            }
        } finally {
            refreshing = false;
        }
    }
}
