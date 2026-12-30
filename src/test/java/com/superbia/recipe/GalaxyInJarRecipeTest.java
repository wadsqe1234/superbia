package com.superbia.recipe;

import com.google.gson.JsonArray;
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

/** Pure-JVM checks for the 3.1.2 Galaxy in a Jar recipe rebalance. */
class GalaxyInJarRecipeTest {
    private static final Path RECIPE = Path.of("src/main/resources/data/superbia/recipe/galaxy_in_jar.json");

    private static JsonObject recipe() throws IOException {
        return JsonParser.parseString(Files.readString(RECIPE, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> pattern(JsonObject recipe) {
        List<String> rows = new ArrayList<>();
        for (JsonElement row : recipe.getAsJsonArray("pattern")) {
            rows.add(row.getAsString());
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

    @Test
    void patternIsTheSuppliedNineByNineGridWithBlankA() throws IOException {
        JsonObject recipe = recipe();
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
        List<String> rows = pattern(recipe);
        assertEquals(List.of(
                " WWWWWWW ",
                " WWWWWWW ",
                "  GG GG  ",
                " GDDDDDG ",
                " GD NN G ",
                " GDDHDDG ",
                " G NN DG ",
                " GDDDDDG ",
                " GGGGGGG "), rows);
        assertEquals(9, rows.size());
        for (String line : rows) {
            assertEquals(9, line.length());
        }
    }

    @Test
    void keysUsePlanksGlassAndNetherStarTagsPlusDarkMatterAndBlackHole() throws IOException {
        Map<String, String> keys = keys(recipe());
        assertEquals(Map.of(
                "W", "#minecraft:planks",
                "G", "#c:glass_blocks",
                "N", "#c:nether_stars",
                "D", "superbia:artificial_dark_matter",
                "H", "superbia:tiny_artificial_blackhole"), keys);
        assertFalse(keys.containsKey("A"), "A is an empty slot and must not be a key");
        assertFalse(keys.containsKey("X"), "the old dark-matter key must be gone");
        assertFalse(keys.containsKey("S"), "the old literal nether-star key must be gone");
        assertFalse(keys.containsKey("O"), "the old black-hole key must be gone");
    }

    @Test
    void countsMatchTheGridAndOutputIsOneGalaxyInAJar() throws IOException {
        JsonObject recipe = recipe();
        Map<Character, Integer> counts = new HashMap<>();
        for (String line : pattern(recipe)) {
            for (char c : line.toCharArray()) {
                counts.merge(c, 1, Integer::sum);
            }
        }
        assertEquals(14, counts.get('W'), "two rows of seven planks each");
        assertEquals(21, counts.get('G'), "4 + 2 + 2 + 2 + 2 + 2 + 7 glass blocks");
        assertEquals(16, counts.get('D'), "5 + 1 + 4 + 1 + 5 Artificial Dark Matter");
        assertEquals(4, counts.get('N'), "two + two Nether Stars in the middle rows");
        assertEquals(1, counts.get('H'), "one Tiny Artificial Black Hole");
        assertEquals(25, counts.get(' '), "25 A positions are empty");
        assertEquals(81, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(6, counts.size(), "only W, G, N, D, H and the blank A positions may appear");

        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:galaxy_in_jar", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }
}
