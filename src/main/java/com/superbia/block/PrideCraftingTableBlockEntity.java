package com.superbia.block;

import com.superbia.ModBlocks;
import com.superbia.ModRecipes;
import com.superbia.menu.PrideCraftingTableMenu;
import com.superbia.recipe.PrideCraftingPlan;
import com.superbia.recipe.PrideCraftingTableRecipeInput;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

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
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
    }

    /**
     * Resolves the current recipe and full per-slot crafting plan. Returns {@code null} on the
     * client or when no recipe matches. Only the server may execute a plan.
     */
    public PrideCraftingPlan currentPlan() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return null;
        }
        ItemStack[] grid = new ItemStack[PrideCraftingTableMenu.INPUT_SLOTS];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = this.items.get(i);
        }
        PrideCraftingTableRecipeInput input = new PrideCraftingTableRecipeInput(grid);
        // Shaped recipes keep precedence for backwards compatibility; shapeless is queried only
        // when no shaped recipe matches.
        var shaped = serverLevel.recipeAccess().getRecipeFor(ModRecipes.prideForgeType(), input, serverLevel);
        if (shaped.isPresent()) {
            return shaped.get().value().plan(input).orElse(null);
        }
        return serverLevel.recipeAccess()
                .getRecipeFor(ModRecipes.prideForgeShapelessType(), input, serverLevel)
                .flatMap(holder -> holder.value().plan(input))
                .orElse(null);
    }

    /** True only when this block entity is attached to a live server level. */
    public boolean isServerSide() {
        return this.level instanceof ServerLevel;
    }

    /**
     * 重新求解配方并写回结果格。只在服务端执行；客户端拿到的是同步下来的槽位内容。
     */
    public void refreshResult() {
        Level level = this.level;
        if (refreshing || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        refreshing = true;
        try {
            PrideCraftingPlan plan = currentPlan();
            ItemStack computed = plan == null ? ItemStack.EMPTY : plan.result();

            ItemStack current = this.items.get(PrideCraftingTableMenu.RESULT_SLOT);
            if (!ItemStack.matches(current, computed)) {
                this.items.set(PrideCraftingTableMenu.RESULT_SLOT, computed);
                this.setChanged();
            }
        } finally {
            refreshing = false;
        }
    }

    /** Recomputes and applies the current plan; used by normal result-slot pickup. */
    public boolean applyCurrentCraft(Player player) {
        if (player == null) {
            return false;
        }
        PrideCraftingPlan plan = currentPlan();
        return plan != null && applyCraftPlan(player, plan);
    }

    /**
     * Applies an already-resolved plan atomically on the server. Consumed stacks shrink by one;
     * explicit/automatic remainders go to the player's inventory (overflow drops); durability-costed
     * tools stay in their original slots and gain damage, breaking when damage reaches max.
     */
    public boolean applyCraftPlan(Player player, PrideCraftingPlan plan) {
        if (!(this.level instanceof ServerLevel) || plan == null) {
            return false;
        }
        for (PrideCraftingPlan.SlotUse use : plan.uses()) {
            int slot = use.slot();
            ItemStack stack = this.items.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (use.consume()) {
                stack.shrink(1);
                if (stack.isEmpty()) {
                    this.items.set(slot, ItemStack.EMPTY);
                }
                ItemStack remainder = use.remainder();
                if (!remainder.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(remainder.copy());
                }
            } else if (use.durabilityCost() > 0 && stack.isDamageableItem()) {
                long after = (long) stack.getDamageValue() + use.durabilityCost();
                if (after >= stack.getMaxDamage()) {
                    stack.shrink(1);
                    if (stack.isEmpty()) {
                        this.items.set(slot, ItemStack.EMPTY);
                    }
                } else {
                    stack.setDamageValue((int) after);
                }
            }
        }
        setChanged();
        refreshResult();
        return true;
    }
}
