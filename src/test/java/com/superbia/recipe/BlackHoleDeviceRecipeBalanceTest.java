package com.superbia.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Pure-JVM checks for the rebalanced Artificial Black Hole Drive and Reader recipes (26 string-key shape). */
class BlackHoleDeviceRecipeBalanceTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/superbia/recipe");

    private static JsonObject readRecipe(String name) throws IOException {
        return JsonParser.parseString(Files.readString(RECIPES.resolve(name), StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    private static List<String> patternRows(JsonObject recipe) {
        List<String> rows = new ArrayList<>();
        for (JsonElement element : recipe.getAsJsonArray("pattern")) {
            rows.add(element.getAsString());
        }
        return rows;
    }

    private static Map<String, String> keys(JsonObject recipe) {
        Map<String, String> keys = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : recipe.getAsJsonObject("key").entrySet()) {
            keys.put(entry.getKey(), entry.getValue().getAsString());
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
        JsonObject recipe = readRecipe("artificial_blackhole_drive.json");
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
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
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:artificial_blackhole_drive", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }

    @Test
    void readerRecipeUsesTheSuppliedFiveByFiveGridAndKeys() throws IOException {
        JsonObject recipe = readRecipe("artificial_blackhole_reader.json");
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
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
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:artificial_blackhole_reader", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }
}
