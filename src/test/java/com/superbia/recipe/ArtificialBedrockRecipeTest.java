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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Artificial Bedrock recipe's stone outer ring. */
class ArtificialBedrockRecipeTest {
    private static final Path RECIPE = Path.of("src/main/resources/data/superbia/recipe/artificial_bedrock.json");

    private static String readText(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact() throws IOException {
        return readText(RECIPE).replaceAll("\\s+", "");
    }

    private static List<String> patternRows() throws IOException {
        // Keep the raw text: compacting would delete the significant spaces inside pattern rows.
        Matcher pattern = Pattern.compile("\"pattern\"\\s*:\\s*\\[([\\s\\S]*?)]").matcher(readText(RECIPE));
        assertTrue(pattern.find());
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]*)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        return rows;
    }

    @Test
    void outermostRingIsStoneWhileInnerDeepslateRingAndObsidianCoreStay() throws IOException {
        List<String> rows = patternRows();
        assertEquals(List.of(
                "         ",
                " SSSSSSS ",
                " SDDDDDS ",
                " SDXXXDS ",
                " SDXXXDS ",
                " SDXXXDS ",
                " SDDDDDS ",
                " SSSSSSS ",
                "         "), rows);
        for (String row : rows) {
            assertEquals(9, row.length());
        }
    }

    @Test
    void keysAreStoneDeepslateAndObsidianAndCountsMatch() throws IOException {
        String recipe = compact();
        Map<String, String> keys = new HashMap<>();
        Matcher key = Pattern.compile("\"([A-Z])\":\\{\"item\":\"([^\"]+)\"}").matcher(recipe);
        while (key.find()) {
            keys.put(key.group(1), key.group(2));
        }
        assertEquals(Map.of(
                "S", "minecraft:stone",
                "D", "minecraft:deepslate",
                "X", "minecraft:obsidian"), keys);

        Map<Character, Integer> counts = new HashMap<>();
        for (String line : patternRows()) {
            for (char c : line.toCharArray()) {
                if (c != ' ') {
                    counts.merge(c, 1, Integer::sum);
                }
            }
        }
        assertEquals(24, counts.get('S'), "7×7 outermost ring is stone");
        assertEquals(16, counts.get('D'), "inner ring around the 3×3 obsidian core stays deepslate");
        assertEquals(9, counts.get('X'), "3×3 obsidian core unchanged");
        assertEquals(49, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(3, counts.size());
    }

    @Test
    void resultIsOneArtificialBedrockAndGuideExamplesUseTheNewPattern() throws IOException {
        String recipe = compact();
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:artificial_bedrock\",\"count\":1}"));
        for (String docPath : new String[]{
                "docs/kubejs-datapack-guide.zh_cn.md",
                "docs/kubejs-datapack-guide.md"}) {
            Path doc = Path.of(docPath);
            String text = Files.readString(doc, StandardCharsets.UTF_8);
            assertTrue(text.contains(" SDXXXDS "), "JSON example in " + doc);
            assertTrue(text.contains("' SDXXXDS '"), "KubeJS example in " + doc);
            assertTrue(text.contains("S: { item: 'minecraft:stone' }"), "KubeJS key in " + doc);
        }
    }
}
