package com.superbia.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression checks over the actual processed resources on the test runtime classpath.
 * These are intentionally plain-JVM checks: no FML bootstrap or registry binding is needed.
 */
class MigratedDataResourcesTest {
    private static Path resourceDirectory(String absoluteResource) {
        URL url = MigratedDataResourcesTest.class.getResource(absoluteResource);
        assertNotNull(url, absoluteResource);
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Path> jsonFiles(Path root) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .toList();
        }
    }

    private static JsonObject readObject(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** Any object with only an item/tag key is the removed legacy Ingredient shape. */
    private static int legacyIngredientObjects(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            int count = object.size() == 1 && (object.has("item") || object.has("tag")) ? 1 : 0;
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                count += legacyIngredientObjects(entry.getValue());
            }
            return count;
        }
        if (element.isJsonArray()) {
            int count = 0;
            var array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                count += legacyIngredientObjects(array.get(i));
            }
            return count;
        }
        return 0;
    }

    @Test
    void migratedRecipesUseTypedTargetIngredients() throws IOException {
        Path root = resourceDirectory("/data/superbia/recipe");
        List<Path> recipes = jsonFiles(root);
        // 55 previous recipes + the three new 26.1.2-exclusive Superbia gear recipes + the Nether Star recipe.
        assertEquals(59, recipes.size());
        int itemStrings = 0;
        int tagStrings = 0;
        for (Path recipe : recipes) {
            JsonObject json = readObject(recipe);
            assertFalse(json.get("type").getAsString().startsWith("minecraft:smithing_trim"));
            assertEquals(0, legacyIngredientObjects(json), recipe.getFileName().toString());
            JsonElement key = json.get("key");
            if (key != null && key.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : key.getAsJsonObject().entrySet()) {
                    JsonElement value = entry.getValue();
                    if (value.isJsonArray()) {
                        for (JsonElement alternative : value.getAsJsonArray()) {
                            String ingredient = alternative.getAsString();
                            assertTrue(ingredient.contains(":") && !ingredient.startsWith("{"));
                            if (ingredient.startsWith("#")) {
                                tagStrings++;
                            } else {
                                itemStrings++;
                            }
                        }
                    } else {
                        String ingredient = value.getAsString();
                        assertTrue(ingredient.contains(":") && !ingredient.startsWith("{"));
                        if (ingredient.startsWith("#")) {
                            tagStrings++;
                        } else {
                            itemStrings++;
                        }
                    }
                }
            }
        }
        // Only shaped/9x9 recipe key entries; smithing recipe fields are outside "key".
        // Rebalanced galaxy_in_jar replaces 3 literal items (X/S/O) with 2 items (D/H) and adds the c:nether_stars tag.
        // The Nether Star recipe adds 4 item keys + a 2-item Soul Sand/Soul Soil array + 1 arrow tag.
        assertEquals(141, itemStrings);
        assertEquals(9, tagStrings);
    }

    @Test
    void packagedDataHasExpectedMigratedCounts() throws IOException {
        Path data = resourceDirectory("/data");
        List<Path> all = jsonFiles(data);
        assertEquals(148, all.size());
        assertEquals(59, jsonFiles(resourceDirectory("/data/superbia/recipe")).size());
        assertEquals(10, jsonFiles(resourceDirectory("/data/superbia/tags")).size());
        assertEquals(9, jsonFiles(resourceDirectory("/data/c/tags")).size());
        assertEquals(29, jsonFiles(resourceDirectory("/data/minecraft/tags")).size());
        assertEquals(10, jsonFiles(resourceDirectory("/data/superbia/loot_table")).size());
        assertEquals(4, jsonFiles(resourceDirectory("/data/superbia/damage_type")).size());
        assertEquals(22, jsonFiles(resourceDirectory("/data/superbia/advancement")).size());
        assertEquals(5, jsonFiles(resourceDirectory("/data/superbia/guidebook")).size());
    }

    @Test
    void everyRegisteredItemHasTargetInfoDefinition() throws IOException {
        List<Path> definitions = jsonFiles(resourceDirectory("/assets/superbia/items"));
        // Previous definitions + the 4 R2 animal armors + the R3 Origin Core - Virtual Universe + 6 exclusive gear.
        assertEquals(66, definitions.size());
        int shieldSpecial = 0;
        for (Path definition : definitions) {
            JsonObject model = readObject(definition).getAsJsonObject("model");
            assertNotNull(model, definition.getFileName().toString());
            assertTrue(model.has("type"), definition.getFileName().toString());
            String type = model.get("type").getAsString();
            if (definition.getFileName().toString().equals("artificial_dark_matter_crossbow.json")) {
                assertEquals("minecraft:select", type);
                assertEquals("minecraft:charge_type", model.get("property").getAsString());
                assertEquals(2, model.getAsJsonArray("cases").size());
            } else if (definition.getFileName().toString().equals("artificial_bedrock_bow.json")
                    || definition.getFileName().toString().equals("superbia_bow.json")) {
                assertEquals("minecraft:condition", type);
                assertEquals("minecraft:using_item", model.get("property").getAsString());
                JsonObject pulling = model.getAsJsonObject("on_true");
                assertEquals("minecraft:range_dispatch", pulling.get("type").getAsString());
                assertEquals("minecraft:use_duration", pulling.get("property").getAsString());
                assertEquals(2, pulling.getAsJsonArray("entries").size());
            } else if (definition.getFileName().toString().equals("artificial_dark_matter_shield.json")) {
                assertEquals("minecraft:condition", type);
                JsonObject special = model.getAsJsonObject("on_false");
                assertEquals("minecraft:special", special.get("type").getAsString());
                // 暗物质护盾使用模组自定义特殊模型渲染器（ShieldModel 几何 + superbia:entity/artificial_dark_matter_shield 贴图），
                // 不再套用原版 minecraft:shield（那会渲染成原版木盾贴图）。
                assertEquals("superbia:dark_matter_shield", special.getAsJsonObject("model").get("type").getAsString());
                shieldSpecial++;
            } else if (definition.getFileName().toString().equals("artificial_bedrock_spear.json")) {
                assertEquals("minecraft:select", type);
                assertEquals("minecraft:display_context", model.get("property").getAsString());
                assertEquals("superbia:item/artificial_bedrock_spear_in_hand",
                        model.getAsJsonObject("fallback").get("model").getAsString());
                assertEquals(1, model.getAsJsonArray("cases").size());
            } else if (definition.getFileName().toString().equals("superbia_spear.json")) {
                assertEquals("minecraft:select", type);
                assertEquals("minecraft:display_context", model.get("property").getAsString());
                assertEquals("superbia:item/superbia_spear_in_hand",
                        model.getAsJsonObject("fallback").get("model").getAsString());
                assertEquals(1, model.getAsJsonArray("cases").size());
            } else {
                assertEquals("minecraft:model", type, definition.getFileName().toString());
                assertTrue(model.get("model").getAsString().startsWith("superbia:item/"));
            }
        }
        assertEquals(1, shieldSpecial);
    }

    @Test
    void bothCustomArrowsAreInVanillaArrowEntityTag() throws IOException {
        JsonObject tag = readObject(resourceDirectory("/data/minecraft/tags/entity_type").resolve("arrows.json"));
        assertFalse(tag.get("replace").getAsBoolean());
        List<String> values = new java.util.ArrayList<>();
        tag.getAsJsonArray("values").forEach(value -> values.add(value.getAsString()));
        assertEquals(List.of("superbia:superbia_arrow", "superbia:dark_matter_arrow"), values);
    }

    @Test
    void prideTableRecipeDataCountMatchesRegisteredJeiCategoryExpectation() throws IOException {
        int prideTables = 0;
        for (Path recipe : jsonFiles(resourceDirectory("/data/superbia/recipe"))) {
            JsonObject json = readObject(recipe);
            if ("superbia:pride_crafting_table".equals(json.get("type").getAsString())) {
                assertTrue(json.getAsJsonObject("key").size() > 0, recipe.getFileName().toString());
                assertTrue(json.get("pattern").getAsJsonArray().size() <= 9, recipe.getFileName().toString());
                for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("key").entrySet()) {
                    JsonElement value = entry.getValue();
                    if (value.isJsonArray()) {
                        for (JsonElement alternative : value.getAsJsonArray()) {
                            String ingredient = alternative.getAsString();
                            assertTrue(ingredient.startsWith("#") || ingredient.contains(":"),
                                    recipe.getFileName().toString());
                        }
                    } else {
                        String ingredient = value.getAsString();
                        assertTrue(ingredient.startsWith("#") || ingredient.contains(":"),
                                recipe.getFileName().toString());
                    }
                }
                prideTables++;
            }
        }
        // Previous 32 entries plus the two R2 Superbia animal armor recipes, minus the removed Virtual Universe recipe,
        // plus the three new 26.1.2-exclusive Superbia gear recipes and the Nether Star recipe.
        assertEquals(37, prideTables);
    }
}
