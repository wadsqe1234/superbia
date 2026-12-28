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
        if (candidates == null) {
            return false;
        }
        int n = candidates.length;
        if (n == 0) {
            return false;
        }
        for (boolean[] row : candidates) {
            if (row == null || row.length != n) {
                return false;
            }
        }
        int[] slotOwner = new int[n];
        Arrays.fill(slotOwner, -1);
        for (int ingredient = 0; ingredient < n; ingredient++) {
            if (!augment(ingredient, candidates, new boolean[n], slotOwner)) {
                return false;
            }
        }
        return true;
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
