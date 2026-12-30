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
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the R3 recipe data in the 26.1.2 target JSON shape. */
class R3RecipeDataTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/superbia/recipe");
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static JsonObject readRecipe(String name) throws IOException {
        return JsonParser.parseString(Files.readString(RECIPES.resolve(name), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array) {
            values.add(element.getAsString());
        }
        return values;
    }

    private static List<String> pattern(JsonObject recipe) {
        return strings(recipe.getAsJsonArray("pattern"));
    }

    private static Map<String, String> keyMap(JsonObject recipe) {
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
                if (c != ' ') {
                    counts.merge(c, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    @Test
    void originCoreIsATrueShapelessRecipeWithTheExactCreativeOrder() throws IOException {
        JsonObject recipe = readRecipe("pride_origin_core.json");
        assertEquals("superbia:pride_crafting_table_shapeless", recipe.get("type").getAsString());
        assertEquals(List.of(
                "superbia:tiny_artificial_blackhole",
                "superbia:artificial_dark_matter",
                "superbia:pride_copper_core",
                "superbia:pride_iron_core",
                "superbia:pride_gold_core",
                "superbia:pride_diamond_core",
                "superbia:pride_emerald_core",
                "superbia:pride_netherite_core",
                "superbia:pride_coal_core",
                "superbia:pride_redstone_core",
                "superbia:pride_lapis_core",
                "superbia:galaxy_in_jar"),
                strings(recipe.getAsJsonArray("ingredients")));
        assertFalse(recipe.has("pattern"));
        assertFalse(recipe.has("key"));
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:pride_origin_core", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());

        // The shapeless JEI preview fills ingredients row-major from the top-left, so the ingredient
        // list is also the preview order. The nine cores must follow the creative tab order.
        String itemsSource = Files.readString(Path.of("src/main/java/com/superbia/ModItems.java"), StandardCharsets.UTF_8);
        String display = itemsSource.substring(itemsSource.indexOf("displayItems"));
        List<String> creativeCores = new ArrayList<>();
        Matcher coreOrder = Pattern
                .compile("output\\.accept\\(PRIDE_(COPPER|IRON|GOLD|DIAMOND|EMERALD|NETHERITE|COAL|REDSTONE|LAPIS)_CORE\\.get\\(\\)\\)")
                .matcher(display);
        while (coreOrder.find()) {
            creativeCores.add(coreOrder.group(1).toLowerCase(Locale.ROOT));
        }
        List<String> recipeCores = strings(recipe.getAsJsonArray("ingredients")).stream()
                .filter(id -> id.startsWith("superbia:pride_") && id.endsWith("_core"))
                .map(id -> id.substring("superbia:pride_".length(), id.length() - "_core".length()))
                .toList();
        assertEquals(List.of("copper", "iron", "gold", "diamond", "emerald", "netherite", "coal", "redstone", "lapis"),
                recipeCores);
        assertEquals(creativeCores, recipeCores);
    }

    @Test
    void unstableIngotRecipeUsesTheBalancedDarkMatterGrid() throws IOException {
        JsonObject recipe = readRecipe("unstable_superbia_ingot.json");
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
        List<String> rows = pattern(recipe);
        assertEquals(List.of(
                "BBBBBBBBB",
                "BDGD DGDB",
                "B H H H B",
                "BDGD DGDB",
                "BBBBBBBBB"), rows);
        assertTrue(rows.stream().allMatch(row -> row.length() == 9));
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "H", "superbia:tiny_artificial_blackhole",
                "G", "superbia:galaxy_in_jar",
                "D", "superbia:artificial_dark_matter"), keyMap(recipe));
        assertFalse(keyMap(recipe).containsKey("A"), "A is only an empty slot, never a key");
        assertEquals(Map.of('B', 24, 'D', 8, 'G', 4, 'H', 3), counts(rows));
        int blankSlots = 0;
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                if (c == ' ') {
                    blankSlots++;
                }
            }
        }
        assertEquals(6, blankSlots, "the second and fourth rows each have one empty G slot besides the four middle empties");
        String compact = recipe.toString().replaceAll("\\s+", "");
        assertFalse(compact.contains("_core"), "no core item may remain");
        assertTrue(compact.contains("artificial_dark_matter"),
                "the rebalanced recipe must use Artificial Dark Matter");
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:unstable_superbia_ingot", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());

        String zh = Files.readString(LANG.resolve("zh_cn.json"), StandardCharsets.UTF_8);
        String en = Files.readString(LANG.resolve("en_us.json"), StandardCharsets.UTF_8);
        assertTrue(zh.contains("\"guide.superbia.unstable_ingot.text\": \"通过融合人造基岩、微型人造黑洞与罐中星系的力量"));
        assertTrue(zh.contains("虽然它极不稳定；这种不稳定性在一些大规模杀伤性武器上可能会有很大的应用潜力。"));
        assertFalse(zh.contains("但它极不稳定"));
        assertFalse(zh.contains("还需要更多的材料投入"));
        assertTrue(en.contains("\"guide.superbia.unstable_ingot.text\": \"Only by fusing Artificial Bedrock, Tiny Artificial Black Holes and Galaxy in a Jar"));
        assertTrue(en.contains("Although it is extremely unstable, that instability may have great potential in certain weapons of mass destruction."));
        assertFalse(en.contains("further materials must be invested"));
    }

    @Test
    void superbiaIngotRecipeUsesOriginCoreAndKeepsTheTwoUnstableIngotsFromTheGrid() throws IOException {
        JsonObject recipe = readRecipe("superbia_ingot.json");
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
        List<String> rows = pattern(recipe);
        assertEquals(List.of(
                "BBBBBBBBB",
                "BCHCUCHCB",
                "BHCHCHCHB",
                "BCHCUCHCB",
                "BBBBBBBBB"), rows);
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "C", "superbia:pride_origin_core",
                "H", "superbia:tiny_artificial_blackhole",
                "U", "superbia:unstable_superbia_ingot"), keyMap(recipe));
        assertEquals(Map.of('B', 24, 'C', 11, 'H', 8, 'U', 2), counts(rows));
        String compact = recipe.toString().replaceAll("\\s+", "");
        assertFalse(compact.contains("virtual_universe"), "the old Virtual Universe ingredient must be gone");
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:superbia_ingot", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }

    @Test
    void artificialBedrockOuterRingIsStoneAndInnerRingsStay() throws IOException {
        JsonObject recipe = readRecipe("artificial_bedrock.json");
        assertEquals("superbia:pride_crafting_table", recipe.get("type").getAsString());
        List<String> rows = pattern(recipe);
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
        assertTrue(rows.stream().allMatch(row -> row.length() == 9));
        assertEquals(Map.of(
                "S", "minecraft:stone",
                "D", "minecraft:deepslate",
                "X", "minecraft:obsidian"), keyMap(recipe));
        assertEquals(Map.of('S', 24, 'D', 16, 'X', 9), counts(rows));
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("superbia:artificial_bedrock", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }
}
