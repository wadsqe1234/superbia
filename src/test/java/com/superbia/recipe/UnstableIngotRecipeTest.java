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

/** Pure-JVM checks for the new 5×9 Unstable Superbia Ingot recipe (nine cores removed). */
class UnstableIngotRecipeTest {
    private static final Path RECIPE =
            Path.of("src/main/resources/data/superbia/recipe/unstable_superbia_ingot.json");
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void patternIsTheSuppliedFiveByNineGrid() throws IOException {
        String recipe = compact(RECIPE);
        Matcher pattern = Pattern.compile("\"pattern\":\\[(.*?)]").matcher(recipe);
        assertTrue(pattern.find(), "recipe must contain a pattern array");
        List<String> rows = new ArrayList<>();
        Matcher row = Pattern.compile("\"([^\"]+)\"").matcher(pattern.group(1));
        while (row.find()) {
            rows.add(row.group(1));
        }
        assertEquals(List.of(
                "BBBBBBBBB",
                "BHGHGHGHB",
                "BGGGGGGGB",
                "BHGHGHGHB",
                "BBBBBBBBB"), rows);
        assertEquals(9, rows.get(0).length());
        for (String line : rows) {
            assertEquals(9, line.length());
        }
    }

    @Test
    void keyContainsOnlyBedrockBlackHoleAndGalaxyAndCountsMatchTheGrid() throws IOException {
        String recipe = compact(RECIPE);
        Map<String, String> keys = new HashMap<>();
        Matcher key = Pattern.compile("\"([A-Z])\":\\{\"item\":\"([^\"]+)\"}").matcher(recipe);
        while (key.find()) {
            keys.put(key.group(1), key.group(2));
        }
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "H", "superbia:tiny_artificial_blackhole",
                "G", "superbia:galaxy_in_jar"), keys);
        assertFalse(keys.containsKey("C"), "the old copper core slot must be gone");
        assertFalse(recipe.contains("_core"), "no core item may remain in the recipe");
        assertFalse(recipe.contains("artificial_dark_matter"), "no dark matter may remain in the recipe");

        Matcher pattern = Pattern.compile("\"pattern\":\\[(.*?)]").matcher(recipe);
        assertTrue(pattern.find());
        Map<Character, Integer> counts = new HashMap<>();
        Matcher row = Pattern.compile("\"([^\"]+)\"").matcher(pattern.group(1));
        int rows = 0;
        while (row.find()) {
            rows++;
            for (char c : row.group(1).toCharArray()) {
                counts.merge(c, 1, Integer::sum);
            }
        }
        assertEquals(5, rows);
        assertEquals(24, counts.get('B'), "18 border bedrock + 6 side bedrock");
        assertEquals(8, counts.get('H'), "two rows with four Tiny Artificial Black Holes each");
        assertEquals(13, counts.get('G'), "two rows with three Galaxy in a Jar + one full row of seven");
        assertEquals(45, counts.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(3, counts.size(), "only B, H and G may appear in the pattern");
    }

    @Test
    void resultIsOneUnstableIngotOfTheShapedPrideTableType() throws IOException {
        String recipe = compact(RECIPE);
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:unstable_superbia_ingot\",\"count\":1}"));
    }

    @Test
    void guideTextNoLongerClaimsCoresAreUsed() throws IOException {
        String zh = read(LANG.resolve("zh_cn.json"));
        String en = read(LANG.resolve("en_us.json"));
        assertTrue(zh.contains("\"guide.superbia.unstable_ingot.text\": \"通过融合人造基岩、微型人造黑洞与罐中星系的力量"));
        assertTrue(zh.contains("这种不稳定性在一些大规模杀伤性武器上可能会有很大的应用潜力。"));
        assertTrue(zh.contains("虽然它极不稳定；"), "use the concessive 虽然 wording requested by the author");
        assertFalse(zh.contains("但它极不稳定"), "the old contrastive 但它 wording must be gone");
        assertFalse(zh.contains("黑洞/星辰/核心"));
        assertFalse(zh.contains("还需要更多的材料投入"), "old further-processing wording must be gone");
        assertTrue(en.contains("\"guide.superbia.unstable_ingot.text\": \"Only by fusing Artificial Bedrock, Tiny Artificial Black Holes and Galaxy in a Jar"));
        assertTrue(en.contains("Although it is extremely unstable, that instability may have great potential in certain weapons of mass destruction."));
        assertFalse(en.contains("It is extremely unstable, and"));
        assertFalse(en.contains("black holes, stars and cores"));
        assertFalse(en.contains("further materials must be invested"), "old further-processing wording must be gone");
    }
}
