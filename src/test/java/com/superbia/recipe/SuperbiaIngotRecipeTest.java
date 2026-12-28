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

/** Pure-JVM checks for the new 5×9 Superbia Ingot recipe built around Origin Cores. */
class SuperbiaIngotRecipeTest {
    private static final Path RECIPE = Path.of("src/main/resources/data/superbia/recipe/superbia_ingot.json");

    private static String compact() throws IOException {
        return Files.readString(RECIPE, StandardCharsets.UTF_8).replaceAll("\\s+", "");
    }

    private static List<String> patternRows(String recipe) {
        Matcher pattern = Pattern.compile("\"pattern\":\\[(.*?)]").matcher(recipe);
        assertTrue(pattern.find());
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]+)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        return rows;
    }

    @Test
    void patternIsTheSuppliedFiveByNineGrid() throws IOException {
        List<String> rows = patternRows(compact());
        assertEquals(List.of(
                "BBBBBBBBB",
                "BCHCUCHCB",
                "BHCHCHCHB",
                "BCHCUCHCB",
                "BBBBBBBBB"), rows);
        for (String row : rows) {
            assertEquals(9, row.length());
        }
    }

    @Test
    void keyIsExactlyBedrockOriginCoreBlackHoleAndUnstableIngot() throws IOException {
        String recipe = compact();
        Map<String, String> keys = new HashMap<>();
        Matcher key = Pattern.compile("\"([A-Z])\":\\{\"item\":\"([^\"]+)\"}").matcher(recipe);
        while (key.find()) {
            keys.put(key.group(1), key.group(2));
        }
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "C", "superbia:pride_origin_core",
                "H", "superbia:tiny_artificial_blackhole",
                "U", "superbia:unstable_superbia_ingot"), keys);
        assertFalse(recipe.contains("virtual_universe"), "the old Virtual Universe ingredient must be gone");
    }

    @Test
    void cellCountsMatchTheGrid() throws IOException {
        Map<Character, Integer> counts = new HashMap<>();
        for (String line : patternRows(compact())) {
            for (char c : line.toCharArray()) {
                counts.merge(c, 1, Integer::sum);
            }
        }
        assertEquals(24, counts.get('B'), "18 border bedrock + 6 side bedrock");
        assertEquals(11, counts.get('C'), "4 + 3 + 4 Origin Cores");
        assertEquals(8, counts.get('H'), "2 + 4 + 2 Tiny Artificial Black Holes");
        assertEquals(2, counts.get('U'), "Unstable Superbia Ingots above and below the centre");
        assertEquals(45, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(4, counts.size(), "only B, C, H and U may appear in the pattern");
    }

    @Test
    void resultIsOneSuperbiaIngotOfTheShapedPrideTableType() throws IOException {
        String recipe = compact();
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:superbia_ingot\",\"count\":1}"));
    }
}
