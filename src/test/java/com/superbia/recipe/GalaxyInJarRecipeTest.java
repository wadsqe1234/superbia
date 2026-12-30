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

/** Pure-JVM checks for the 3.1.2 Galaxy in a Jar recipe rebalance. */
class GalaxyInJarRecipeTest {
    private static final Path RECIPE =
            Path.of("src/main/resources/data/superbia/recipe/galaxy_in_jar.json");

    private static String read() throws IOException {
        return Files.readString(RECIPE, StandardCharsets.UTF_8);
    }

    private static String compact() throws IOException {
        return read().replaceAll("\\s+", "");
    }

    private static List<String> patternRows() throws IOException {
        Matcher pattern = Pattern.compile("\"pattern\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL).matcher(read());
        assertTrue(pattern.find(), "recipe must contain a pattern array");
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]*)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        return rows;
    }

    private static Map<String, String> keys() throws IOException {
        Matcher key = Pattern.compile("\"([A-Z])\":\\s*\\{\\s*\"(item|tag)\":\\s*\"([^\"]+)\"\\s*}")
                .matcher(read());
        Map<String, String> keys = new HashMap<>();
        while (key.find()) {
            keys.put(key.group(1), key.group(2) + ":" + key.group(3));
        }
        return keys;
    }

    @Test
    void patternIsTheSuppliedNineByNineGridWithBlankA() throws IOException {
        List<String> rows = patternRows();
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
        assertEquals(Map.of(
                "W", "tag:minecraft:planks",
                "G", "tag:c:glass_blocks",
                "N", "tag:c:nether_stars",
                "D", "item:superbia:artificial_dark_matter",
                "H", "item:superbia:tiny_artificial_blackhole"), keys());
        assertFalse(keys().containsKey("A"), "A is an empty slot and must not be a key");
        assertFalse(keys().containsKey("X"), "the old dark-matter key must be gone");
        assertFalse(keys().containsKey("S"), "the old literal nether-star key must be gone");
        assertFalse(keys().containsKey("O"), "the old black-hole key must be gone");
    }

    @Test
    void countsMatchTheGridAndOutputIsOneGalaxyInAJar() throws IOException {
        Map<Character, Integer> counts = new HashMap<>();
        List<String> rows = patternRows();
        for (String line : rows) {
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

        String recipe = compact();
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:galaxy_in_jar\",\"count\":1}"));
    }
}
