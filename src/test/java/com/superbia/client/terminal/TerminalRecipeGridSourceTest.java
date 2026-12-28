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
 * Regression checks that the 26.1.2 terminal guide has exactly one standardized 9×9 recipe
 * ingredient renderer and that both shaped and shapeless cards call it.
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
                "no separate shapeless-only layout class");
    }

    @Test
    void shapedAndShapelessBothCallTheSame26NativeIngredientRenderer() throws IOException {
        String source = terminalSource();
        String renderer = between(source, "private void drawRecipeIngredient(",
                "private void drawPatternGrid(");
        assertTrue(renderer.contains("GuiGraphicsExtractor graphics"));
        assertTrue(renderer.contains("graphics.pose().pushMatrix();"));
        assertTrue(renderer.contains("graphics.pose().translate(x, y);"));
        assertTrue(renderer.contains("graphics.pose().scale(RECIPE_ITEM_SCALE, RECIPE_ITEM_SCALE);"));
        assertTrue(renderer.contains("graphics.item(option, 0, 0);"));
        assertTrue(renderer.contains("graphics.pose().popMatrix();"));

        String shaped = between(source, "private void drawPatternGrid(", "private int drawRichText(");
        assertTrue(shaped.contains("drawRecipeIngredient(graphics, ing,"));
        assertFalse(shaped.contains("pose().scale("), "shaped must not carry its own scaling duplicate");
        assertFalse(shaped.contains("graphics.item(option, 0, 0)"), "shaped must not render ingredients itself");

        String shapeless = between(source,
                "if (recipe instanceof PrideShapelessRecipe shapeless)",
                "drawCraftingIngredients(graphics, craftIngredients(recipe)");
        assertTrue(shapeless.contains("drawRecipeIngredient(graphics, unordered.get(i),"));
        assertFalse(shapeless.contains("pose().scale("), "shapeless must not carry its own scaling duplicate");
        assertFalse(shapeless.contains("graphics.item(option, 0, 0)"), "shapeless must not render ingredients itself");
        assertFalse(shapeless.contains("Math.sqrt"), "must never use the compact square-ish layout");

        assertEquals(2, source.split("drawRecipeIngredient\\(graphics,", -1).length - 1,
                "exactly two call sites: one shaped, one shapeless");
    }

    @Test
    void shapelessWrapsAfterNineItemsAndFallsBackBelowTheGridOnNarrowPanels() throws IOException {
        String source = terminalSource();
        String shapeless = between(source,
                "if (recipe instanceof PrideShapelessRecipe shapeless)",
                "drawCraftingIngredients(graphics, craftIngredients(recipe)");
        assertTrue(shapeless.contains("int cols = RECIPE_GRID_COLS;"));
        assertTrue(shapeless.contains("int rows = Math.max(1, (count + cols - 1) / cols);"));
        assertTrue(shapeless.contains("int cell = RECIPE_GRID_CELL;"));
        assertTrue(shapeless.contains("width >= blockW + 30"), "wide panel keeps the result to the right");
        assertTrue(shapeless.contains("resultY = y + blockH + 2;"), "narrow panel puts the result below");
        assertTrue(shapeless.contains("arrowsY = y + blockH + 22;"));
    }

    @Test
    void storageAppUsesPortableBlackHoleInformationReaderIcon() throws IOException {
        String storageApp = between(terminalSource(), "int storageIndex = 1;", "Component storageLabel");
        assertTrue(storageApp.contains("com.superbia.block.ReaderRegistrations.MOBILE_READER.get()"),
                "storage app icon must be the Portable Black Hole Information Reader");
        assertFalse(storageApp.contains("ARTIFICIAL_BLACKHOLE_DRIVE.get()"),
                "storage app must not use the black-hole drive icon");
    }
}
