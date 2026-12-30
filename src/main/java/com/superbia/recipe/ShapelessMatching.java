package com.superbia.recipe;

import java.util.Arrays;

/**
 * Pure-JVM bipartite matching for an unordered crafting recipe.
 *
 * <p>{@code candidates[i][j]} is true when required ingredient {@code i} accepts the item in
 * non-empty grid slot {@code j}. A recipe matches only when every ingredient can be assigned its
 * own distinct slot. Overlapping tag ingredients are handled by augmenting paths rather than by
 * greedily taking the first acceptable slot.</p>
 */
final class ShapelessMatching {
    private ShapelessMatching() {}

    /** Matrix must be square ({@code n} ingredients against {@code n} non-empty slots); n = 0 is not craftable. */
    static boolean hasPerfectMatching(boolean[][] candidates) {
        return findPerfectMatching(candidates) != null;
    }

    /**
     * Returns the actual assignment ({@code ingredient i -> column j}) of a perfect matching, or
     * {@code null} when the matrix is invalid or no complete assignment exists. The search order is
     * deterministic (ingredient order, then column order), which is important when two ingredients
     * accept overlapping tags but carry different remainder/durability rules.
     */
    static int[] findPerfectMatching(boolean[][] candidates) {
        if (candidates == null) {
            return null;
        }
        int n = candidates.length;
        if (n == 0) {
            return null;
        }
        for (boolean[] row : candidates) {
            if (row == null || row.length != n) {
                return null;
            }
        }
        int[] slotOwner = new int[n];
        Arrays.fill(slotOwner, -1);
        for (int ingredient = 0; ingredient < n; ingredient++) {
            if (!augment(ingredient, candidates, new boolean[n], slotOwner)) {
                return null;
            }
        }
        int[] ingredientToSlot = new int[n];
        Arrays.fill(ingredientToSlot, -1);
        for (int slot = 0; slot < n; slot++) {
            int ingredient = slotOwner[slot];
            if (ingredient < 0 || ingredient >= n || ingredientToSlot[ingredient] != -1) {
                return null;
            }
            ingredientToSlot[ingredient] = slot;
        }
        for (int assignment : ingredientToSlot) {
            if (assignment < 0) {
                return null;
            }
        }
        return ingredientToSlot;
    }

    private static boolean augment(int ingredient, boolean[][] candidates, boolean[] visitedSlots,
                                   int[] slotOwner) {
        boolean[] accepted = candidates[ingredient];
        for (int slot = 0; slot < accepted.length; slot++) {
            if (!accepted[slot] || visitedSlots[slot]) {
                continue;
            }
            visitedSlots[slot] = true;
            int previousIngredient = slotOwner[slot];
            if (previousIngredient == -1
                    || augment(previousIngredient, candidates, visitedSlots, slotOwner)) {
                slotOwner[slot] = ingredient;
                return true;
            }
        }
        return false;
    }
}
