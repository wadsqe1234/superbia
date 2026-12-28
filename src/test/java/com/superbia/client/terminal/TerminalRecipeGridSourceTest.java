package com.superbia.client.terminal;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression checks that the terminal guide has exactly one standardized 9×9 recipe ingredient
 * renderer and that both shaped and shapeless cards call it.
 */
class TerminalRecipeGridSourceTest {
    private static String terminalSource() throws IOException {
        return Files.readString(Path.of("src/main/java/com/superbia/client/terminal/TerminalScreen.java"),
                StandardCharsets.UTF_8);
    }

    private static String between(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        int end = source.indexOf(endMarker, start);
        assertTrue(start >= 0 && end > start, "missing region " + startMarker + " .. " + endMarker);
        return source.substring(start, end);
    }

    @Test
    void singleStandardGridStyleIsDefinedInTerminalScreen() throws IOException {
        String source = terminalSource();
        assertTrue(source.contains("private static final int RECIPE_GRID_COLS = 9;"));
        assertTrue(source.contains("private static final int RECIPE_GRID_CELL = 12;"));
        assertTrue(source.contains("private static final float RECIPE_ITEM_SCALE = 0.75F;"));
        assertFalse(Files.exists(Path.of("src/main/java/com/superbia/client/terminal/GuideRecipeLayout.java")),
                "the separate one-off layout class must stay deleted");
    }

    @Test
    void shapedAndShapelessBothCallTheSameIngredientRenderer() throws IOException {
        String source = terminalSource();
        String renderer = between(source, "private void drawRecipeIngredient(",
                "private void drawPatternGrid(");
        assertTrue(renderer.contains("graphics.pose().pushPose();"));
        assertTrue(renderer.contains("graphics.pose().translate(x, y, 0);"));
        assertTrue(renderer.contains("graphics.pose().scale(RECIPE_ITEM_SCALE, RECIPE_ITEM_SCALE, 1.0F);"));
        assertTrue(renderer.contains("graphics.renderItem(options[0], 0, 0);"));
        assertTrue(renderer.contains("graphics.pose().popPose();"));

        String shaped = between(source, "private void drawPatternGrid(", "private int drawRichText(");
        assertTrue(shaped.contains("drawRecipeIngredient(graphics, ing,"));
        assertFalse(shaped.contains("pose().scale("), "shaped must not carry its own scaling duplicate");
        assertFalse(shaped.contains("renderItem(options[0]"), "shaped must not render ingredients itself");

        String shapeless = between(source,
                "if (recipe instanceof com.superbia.recipe.PrideShapelessRecipe shapeless)",
                "List<Ingredient> ingredients = recipe.getIngredients();");
        assertTrue(shapeless.contains("drawRecipeIngredient(graphics, unordered.get(i),"));
        assertFalse(shapeless.contains("pose().scale("), "shapeless must not carry its own scaling duplicate");
        assertFalse(shapeless.contains("renderItem(options[0]"), "shapeless must not render ingredients itself");

        assertEquals(2, source.split("drawRecipeIngredient\\(graphics,", -1).length - 1,
                "exactly two call sites: one shaped, one shapeless");
    }

    @Test
    void shapelessStillWrapsAfterNineItemsWithTheSharedCell() throws IOException {
        String source = terminalSource();
        String shapeless = between(source,
                "if (recipe instanceof com.superbia.recipe.PrideShapelessRecipe shapeless)",
                "List<Ingredient> ingredients = recipe.getIngredients();");
        assertTrue(shapeless.contains("int cols = RECIPE_GRID_COLS;"));
        assertTrue(shapeless.contains("int rows = Math.max(1, (count + cols - 1) / cols);"));
        assertTrue(shapeless.contains("int cell = RECIPE_GRID_CELL;"));
        assertFalse(shapeless.contains("Math.sqrt"), "must never fall back to the compact square-ish layout");
        assertFalse(shapeless.contains("INGREDIENT_SCALE"), "shapeless uses the shared renderer, not its own scale");
    }
}
