package com.superbia.recipe;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A server-side plan describing how each matched input slot changes when the result is taken.
 *
 * <p>Every operation is either a normal consumption (optionally returning one remainder stack)
 * or a durability cost that keeps the original stack in its slot. The plan is built from the
 * actual matched slots, so shaped translation and shapeless ingredient-to-slot assignments are
 * applied to the right stacks.</p>
 */
public record PrideCraftingPlan(ItemStack result, List<SlotUse> uses) {
    public PrideCraftingPlan {
        result = result.copy();
        uses = List.copyOf(uses);
    }

    public record SlotUse(int slot, boolean consume, int durabilityCost, ItemStack remainder) {
        public SlotUse {
            if (slot < 0 || slot >= PrideCraftingTableRecipe.GRID * PrideCraftingTableRecipe.GRID) {
                throw new IllegalArgumentException("slot out of range: " + slot);
            }
            if (consume == (durabilityCost > 0)) {
                throw new IllegalArgumentException("slot must either consume or have a positive durability cost");
            }
            if (durabilityCost < 0) {
                throw new IllegalArgumentException("durability cost must not be negative");
            }
            if (!consume && remainder != null && !remainder.isEmpty()) {
                throw new IllegalArgumentException("a durability-costed slot cannot also return a remainder");
            }
            remainder = remainder == null || remainder.isEmpty() ? ItemStack.EMPTY : remainder.copy();
        }

        public static SlotUse consumed(int slot, ItemStack remainder) {
            return new SlotUse(slot, true, 0, remainder);
        }

        public static SlotUse durability(int slot, int cost) {
            if (cost <= 0) {
                throw new IllegalArgumentException("durability cost must be positive");
            }
            return new SlotUse(slot, false, cost, ItemStack.EMPTY);
        }
    }
}
