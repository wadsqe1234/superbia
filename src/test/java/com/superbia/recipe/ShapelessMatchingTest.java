package com.superbia.recipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShapelessMatchingTest {

    /** Builds a square candidate matrix; '1' means the ingredient accepts that non-empty slot. */
    private static boolean[][] matrix(String... rows) {
        boolean[][] result = new boolean[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            result[i] = new boolean[rows[i].length()];
            for (int j = 0; j < rows[i].length(); j++) {
                result[i][j] = rows[i].charAt(j) == '1';
            }
        }
        return result;
    }

    @Test
    void exactDiagonalMatches() {
        assertTrue(ShapelessMatching.hasPerfectMatching(matrix(
                "100",
                "010",
                "001")));
    }

    @Test
    void reassignsAnEarlierChoiceWhenALaterIngredientNeedsThatSlot() {
        // Ingredient 0 accepts slot 0 and 1; ingredient 1 only accepts slot 0.
        // A greedy assignment would give slot 0 to ingredient 0 and then fail; augmenting swaps them.
        assertTrue(ShapelessMatching.hasPerfectMatching(matrix(
                "110",
                "100",
                "001")));
        assertTrue(ShapelessMatching.hasPerfectMatching(matrix(
                "11",
                "10")));
    }

    @Test
    void overlappingTagIngredientsFindAValidOneToOneAssignment() {
        // Three ingredients whose accepted items overlap heavily, with a unique perfect matching:
        // ingredient2 -> slot2, ingredient1 -> slot1, ingredient0 -> slot0.
        assertTrue(ShapelessMatching.hasPerfectMatching(matrix(
                "110",
                "011",
                "001")));
        // Same item/tag accepted by every ingredient is fine while distinct slots exist.
        assertTrue(ShapelessMatching.hasPerfectMatching(matrix(
                "11111",
                "11111",
                "11111",
                "11111",
                "11111")));
    }

    @Test
    void rejectsWhenTwoIngredientsCompeteForTheSameSingleSlot() {
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix(
                "10",
                "10")));
        // Hall violation: all three ingredients together accept only two distinct slots.
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix(
                "110",
                "110",
                "110")));
    }

    @Test
    void rejectsIngredientWithNoAcceptableSlot() {
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix(
                "10",
                "00")));
    }

    @Test
    void rejectsEmptyOrMalformedMatrices() {
        assertFalse(ShapelessMatching.hasPerfectMatching(null));
        assertFalse(ShapelessMatching.hasPerfectMatching(new boolean[0][]));
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix("10", "101")));
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix("100", "010")));
        assertFalse(ShapelessMatching.hasPerfectMatching(new boolean[][] {null}));
    }

    @Test
    void handlesTheMaximumNineByNineIngredientCount() {
        boolean[][] full = new boolean[81][81];
        for (int i = 0; i < 81; i++) {
            for (int j = 0; j < 81; j++) {
                full[i][j] = true;
            }
        }
        assertTrue(ShapelessMatching.hasPerfectMatching(full));
        // Every ingredient only accepts slot 0: impossible for more than one ingredient.
        assertFalse(ShapelessMatching.hasPerfectMatching(matrix(
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000",
                "1000000000")));
    }

    @Test
    void resultDoesNotDependOnSlotOrder() {
        // Reversing the slot columns of a solvable matrix must not change the answer.
        boolean[][] forward = matrix(
                "1100",
                "0110",
                "0011",
                "1001");
        boolean[][] reversed = new boolean[4][4];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                reversed[i][j] = forward[i][3 - j];
            }
        }
        assertTrue(ShapelessMatching.hasPerfectMatching(forward));
        assertTrue(ShapelessMatching.hasPerfectMatching(reversed));
    }

    @Test
    void returnsTheActualIngredientToSlotAssignment() {
        // Ingredient 0 can use slot 0 or 1; ingredient 1 only slot 0. The augmenting path must
        // move ingredient 0 to slot 1 so ingredient 1 gets slot 0.
        int[] assignment = ShapelessMatching.findPerfectMatching(matrix(
                "110",
                "100",
                "001"));
        assertNotNull(assignment);
        assertArrayEquals(new int[] {1, 0, 2}, assignment);

        // Invalid or unsolvable matrices have no plan to execute.
        assertNull(ShapelessMatching.findPerfectMatching(matrix("10", "10")));
        assertNull(ShapelessMatching.findPerfectMatching(matrix("10", "101")));
        assertNull(ShapelessMatching.findPerfectMatching(new boolean[0][]));
    }
}
