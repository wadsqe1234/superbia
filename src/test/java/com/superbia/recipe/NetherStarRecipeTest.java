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

/** Pure-JVM checks for the Nether Star recipe and its durability-cost inputs. */
class NetherStarRecipeTest {
    private static final Path RECIPE = Path.of("src/main/resources/data/superbia/recipe/nether_star.json");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static List<String> patternRows() throws IOException {
        Matcher pattern = Pattern.compile("\"pattern\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL)
                .matcher(read(RECIPE));
        assertTrue(pattern.find(), "recipe must contain a pattern array");
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]*)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        return rows;
    }

    @Test
    void patternFollowsTheSuppliedWitherStarGridWithBlankA() throws IOException {
        List<String> rows = patternRows();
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
    void keysAndCountsMatchTheGrid() throws IOException {
        String recipe = read(RECIPE);
        Map<String, String> keys = new HashMap<>();
        Matcher key = Pattern.compile("\"([A-Z])\":\\s*\\{\\s*\"(item|tag)\":\\s*\"([^\"]+)\"\\s*}")
                .matcher(recipe);
        while (key.find()) {
            keys.put(key.group(1), key.group(2) + ":" + key.group(3));
        }
        assertEquals(Map.of(
                "H", "item:minecraft:wither_skeleton_skull",
                "B", "item:superbia:artificial_bedrock_sword",
                "C", "item:superbia:artificial_bedrock_axe",
                "D", "item:superbia:artificial_bedrock_bow",
                "R", "tag:minecraft:arrows"), keys);
        assertFalse(keys.containsKey("A"), "A is an empty slot and must not be a key");
        String compact = recipe.replaceAll("\\s+", "");
        assertTrue(compact.contains("\"S\":[{\"item\":\"minecraft:soul_sand\"},{\"item\":\"minecraft:soul_soil\"}]"),
                "S must accept Soul Sand or Soul Soil directly, without adding a new tag");
        assertFalse(compact.contains("wither_summon_base_blocks"));

        Map<Character, Integer> counts = new HashMap<>();
        for (String line : patternRows()) {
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
        Matcher costs = Pattern.compile("\"durability_cost\"\\s*:\\s*\\{(.*?)}", Pattern.DOTALL)
                .matcher(read(RECIPE));
        assertTrue(costs.find(), "recipe must declare durability_cost");
        Map<String, Integer> actual = new HashMap<>();
        Matcher entry = Pattern.compile("\"([A-Z])\"\\s*:\\s*(\\d+)").matcher(costs.group(1));
        while (entry.find()) {
            actual.put(entry.group(1), Integer.parseInt(entry.group(2)));
        }
        assertEquals(Map.of("B", 1, "C", 1, "D", 1), actual);
    }

    @Test
    void outputIsOneNetherStarWithArrowTagAndSoulBaseItems() throws IOException {
        String recipe = read(RECIPE).replaceAll("\\s+", "");
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"minecraft:nether_star\",\"count\":1}"));
        assertTrue(recipe.contains("\"R\":{\"tag\":\"minecraft:arrows\"}"));
        assertTrue(recipe.contains("\"S\":[{\"item\":\"minecraft:soul_sand\"},{\"item\":\"minecraft:soul_soil\"}]"));
        assertFalse(recipe.contains("wither_summon_base_blocks"));
    }
}
