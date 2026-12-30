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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the 26.1.2 Nether Star recipe and its durability-cost inputs. */
class NetherStarRecipeTest {
    private static final Path RECIPE = Path.of("src/main/resources/data/superbia/recipe/nether_star.json");

    private static JsonObject recipe() throws IOException {
        return JsonParser.parseString(Files.readString(RECIPE, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> patternRows(JsonObject recipe) {
        List<String> rows = new ArrayList<>();
        for (JsonElement row : recipe.getAsJsonArray("pattern")) {
            rows.add(row.getAsString());
        }
        return rows;
    }

    @Test
    void patternFollowsTheSuppliedWitherStarGridWithBlankA() throws IOException {
        List<String> rows = patternRows(recipe());
        assertEquals(List.of(
                " R ",
                "HHH",
                "SSS",
                "BSC",
                " D "), rows);
        assertEquals(5, rows.size());
        for (String line : rows) {
            assertEquals(3, line.length());
        }
    }

    @Test
    void keysAndCountsMatchTheGridInTargetFormat() throws IOException {
        JsonObject recipe = recipe();
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:wither_skeleton_skull", key.get("H").getAsString());
        assertEquals("superbia:artificial_bedrock_sword", key.get("B").getAsString());
        assertEquals("superbia:artificial_bedrock_axe", key.get("C").getAsString());
        assertEquals("superbia:artificial_bedrock_bow", key.get("D").getAsString());
        assertEquals("#minecraft:arrows", key.get("R").getAsString());
        assertFalse(key.has("A"), "A is an empty slot and must not be a key");
        assertEquals("[\"minecraft:soul_sand\",\"minecraft:soul_soil\"]", key.get("S").toString(),
                "S must accept Soul Sand or Soul Soil directly, without adding a new tag");
        assertFalse(recipe.toString().contains("wither_summon_base_blocks"));

        Map<Character, Integer> counts = new HashMap<>();
        for (String line : patternRows(recipe)) {
            for (char c : line.toCharArray()) {
                counts.merge(c, 1, Integer::sum);
            }
        }
        assertEquals(3, counts.get('H'));
        assertEquals(4, counts.get('S'), "three in the middle row and one between the axe and sword");
        assertEquals(1, counts.get('B'));
        assertEquals(1, counts.get('C'));
        assertEquals(1, counts.get('D'));
        assertEquals(1, counts.get('R'));
        assertEquals(4, counts.get(' '), "two leading/trailing blanks in row 1 and two in row 5");
        assertEquals(15, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(7, counts.size());
    }

    @Test
    void swordAxeAndBowCostOneDurabilityWhileOtherInputsAreConsumed() throws IOException {
        JsonObject costs = recipe().getAsJsonObject("durability_cost");
        Map<String, Integer> actual = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : costs.entrySet()) {
            actual.put(entry.getKey(), entry.getValue().getAsInt());
        }
        assertEquals(Map.of("B", 1, "C", 1, "D", 1), actual);
    }

    @Test
    void outputIsOneNetherStarWithArrowTagAndSoulBaseItems() throws IOException {
        JsonObject recipe = recipe();
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("minecraft:nether_star", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals("#minecraft:arrows", key.get("R").getAsString());
        JsonArray souls = key.getAsJsonArray("S");
        List<String> soulItems = new ArrayList<>();
        for (JsonElement element : souls) {
            soulItems.add(element.getAsString());
        }
        assertEquals(List.of("minecraft:soul_sand", "minecraft:soul_soil"), soulItems);
        assertFalse(recipe.toString().contains("wither_summon_base_blocks"));
    }
}
