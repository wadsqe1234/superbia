package com.superbia.recipe;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the rebalanced Artificial Black Hole Drive and Reader recipes. */
class BlackHoleDeviceRecipeBalanceTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/superbia/recipe");

    private static String compact(String name) throws IOException {
        return Files.readString(RECIPES.resolve(name), StandardCharsets.UTF_8).replaceAll("\\s+", "");
    }

    private static List<String> patternRows(String recipe) {
        Matcher pattern = Pattern.compile("\"pattern\":\\[(.*?)]").matcher(recipe);
        assertTrue(pattern.find(), "recipe must contain a pattern array");
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]+)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        return rows;
    }

    private static Map<String, String> keys(String recipe) {
        Map<String, String> keys = new HashMap<>();
        Matcher key = Pattern.compile("\"([A-Z])\":\\{\"item\":\"([^\"]+)\"}").matcher(recipe);
        while (key.find()) {
            keys.put(key.group(1), key.group(2));
        }
        return keys;
    }

    private static Map<Character, Integer> counts(List<String> rows) {
        Map<Character, Integer> counts = new HashMap<>();
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                counts.merge(c, 1, Integer::sum);
            }
        }
        return counts;
    }

    @Test
    void driveRecipeUsesTheSuppliedSevenByFiveGridAndKeys() throws IOException {
        String recipe = compact("artificial_blackhole_drive.json");
        List<String> rows = patternRows(recipe);
        assertEquals(List.of(
                "BBBBB",
                "BDPDB",
                "BDCDB",
                "BCHCB",
                "BDCDB",
                "BDDDB",
                "BBBBB"), rows);
        assertEquals(7, rows.size());
        for (String row : rows) {
            assertEquals(5, row.length());
        }
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "D", "superbia:artificial_dark_matter",
                "H", "superbia:tiny_artificial_blackhole",
                "C", "superbia:pride_redstone_core",
                "P", "superbia:pride_copper_core"), keys(recipe));
        Map<Character, Integer> counts = counts(rows);
        assertEquals(20, counts.get('B'));
        assertEquals(9, counts.get('D'));
        assertEquals(1, counts.get('H'));
        assertEquals(4, counts.get('C'));
        assertEquals(1, counts.get('P'));
        assertEquals(35, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(5, counts.size());
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:artificial_blackhole_drive\",\"count\":1}"));
    }

    @Test
    void readerRecipeUsesTheSuppliedFiveByFiveGridAndKeys() throws IOException {
        String recipe = compact("artificial_blackhole_reader.json");
        List<String> rows = patternRows(recipe);
        assertEquals(List.of(
                "BBBBB",
                "BDHDB",
                "BDCDB",
                "BDDDB",
                "BBBBB"), rows);
        assertEquals(5, rows.size());
        for (String row : rows) {
            assertEquals(5, row.length());
        }
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "D", "superbia:artificial_dark_matter",
                "H", "superbia:tiny_artificial_blackhole",
                "C", "superbia:pride_redstone_core"), keys(recipe));
        assertFalse(keys(recipe).containsKey("P"), "copper core must be removed from the Reader recipe");
        Map<Character, Integer> counts = counts(rows);
        assertEquals(16, counts.get('B'));
        assertEquals(7, counts.get('D'));
        assertEquals(1, counts.get('H'));
        assertEquals(1, counts.get('C'));
        assertEquals(25, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(4, counts.size());
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:artificial_blackhole_reader\",\"count\":1}"));
    }
}
