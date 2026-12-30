package com.superbia.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the destructive removal of Virtual Universe in the 26.1.2 layout. */
class VirtualUniverseRemovalTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path DATA = RES.resolve("data/superbia");
    private static final Path ASSETS = RES.resolve("assets/superbia");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    private static JsonObject json(Path path) throws IOException {
        return JsonParser.parseString(read(path)).getAsJsonObject();
    }

    @Test
    void itemAssetsRegistrationTranslationEntryAndTagsAreAllRemoved() throws IOException {
        for (String rel : new String[]{
                "assets/superbia/items/virtual_universe.json",
                "assets/superbia/models/item/virtual_universe.json",
                "assets/superbia/textures/item/virtual_universe.png",
                "assets/superbia/textures/item/virtual_universe.png.mcmeta",
                "data/superbia/recipe/virtual_universe.json",
                "data/superbia/advancement/progress/virtualuniverse.json"}) {
            assertFalse(Files.exists(RES.resolve(rel)), "must be deleted: " + rel);
        }
        String items = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertFalse(items.contains("VIRTUAL_UNIVERSE"));
        assertFalse(read(Path.of("src/main/java/com/superbia/event/ItemDescriptions.java"))
                .contains("VIRTUAL_UNIVERSE"));
        assertFalse(read(Path.of("src/main/java/com/superbia/api/SuperbiaItems.java"))
                .contains("VIRTUAL_UNIVERSE"));
        String guide = compact(DATA.resolve("guidebook/materials.json"));
        assertFalse(guide.contains("virtual_world"));
        assertFalse(guide.contains("virtual_universe"));
        for (String tag : new String[]{"immortal.json", "compressor_blacklist.json"}) {
            assertFalse(compact(DATA.resolve("tags/item/" + tag)).contains("virtual_universe"), tag);
        }
        for (String lang : new String[]{"zh_cn.json", "en_us.json"}) {
            JsonObject langJson = json(ASSETS.resolve("lang/" + lang));
            assertEquals(462, langJson.size(), lang + " should keep 445 post-removal plus 6+6 exclusive item keys plus 2 JEI keys plus massive tooltip, rift spear death message and chestplate elytra tooltip");
            for (String removedKey : new String[]{
                    "item.superbia.virtual_universe",
                    "item.superbia.virtual_universe.desc",
                    "advancements.superbia.progress.virtualuniverse.title",
                    "advancements.superbia.progress.virtualuniverse.description",
                    "guide.superbia.virtual_world.title",
                    "guide.superbia.virtual_world.text"}) {
                assertFalse(langJson.has(removedKey), lang + " still has " + removedKey);
            }
        }
    }

    @Test
    void noRecipeReferencesVirtualUniverseAndEquipmentRecipesUseOriginCore() throws IOException {
        Path recipeDir = DATA.resolve("recipe");
        List<Path> recipes = new ArrayList<>();
        try (var stream = Files.list(recipeDir)) {
            stream.filter(p -> p.toString().endsWith(".json")).forEach(recipes::add);
        }
        assertEquals(61, recipes.size(),
                "61 recipes after adding the Nether Star and two Elytra chestplate recipes");
        for (Path recipe : recipes) {
            assertFalse(read(recipe).contains("virtual_universe"),
                    "recipe must not reference removed item: " + recipe.getFileName());
        }
        for (String name : new String[]{"superbia_helmet", "superbia_chestplate", "superbia_sword"}) {
            String recipe = compact(recipeDir.resolve(name + ".json"));
            assertTrue(recipe.contains("\"U\":\"superbia:pride_origin_core\""),
                    name + " key U must now use the Origin Core");
            assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table\""));
            assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:" + name + "\",\"count\":1}"));
        }
    }

    @Test
    void originCoreRecipeDropsVirtualUniverseAndDriveArrayUsesTinyBlackHole() throws IOException {
        JsonObject origin = json(DATA.resolve("recipe/pride_origin_core.json"));
        assertEquals("superbia:pride_crafting_table_shapeless", origin.get("type").getAsString());
        List<String> ingredients = new ArrayList<>();
        for (JsonElement element : origin.getAsJsonArray("ingredients")) {
            ingredients.add(element.getAsString());
        }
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
                "superbia:galaxy_in_jar"), ingredients);
        assertEquals(12, ingredients.size(), "Virtual Universe must be removed from the Origin Core recipe");
        JsonObject originResult = origin.getAsJsonObject("result");
        assertEquals("superbia:pride_origin_core", originResult.get("id").getAsString());
        assertEquals(1, originResult.get("count").getAsInt());

        String array = compact(DATA.resolve("recipe/artificial_blackhole_drive_array.json"));
        assertTrue(array.contains("\"pattern\":[\"BBBCBBB\",\"BDDDDDB\",\"BDHHHDB\",\"CDHHHDC\",\"BDHHHDB\",\"BDDDDDB\",\"BBBCBBB\"]"));
        assertTrue(array.contains("\"H\":\"superbia:tiny_artificial_blackhole\""));
        assertFalse(array.contains("\"V\":"), "the separate Virtual Universe key must be gone");
        assertFalse(array.contains("virtual_universe"));
        assertEquals(1, array.split("\"result\":", -1).length - 1);
        assertTrue(array.contains("\"result\":{\"id\":\"superbia:artificial_blackhole_drive_array\",\"count\":1}"));
    }

    @Test
    void advancementTreeAndDisplayOrderNoLongerMentionVirtualUniverse() throws IOException {
        assertFalse(Files.exists(DATA.resolve("advancement/progress/virtualuniverse.json")));
        assertFalse(compact(DATA.resolve("advancement/progress/origincore.json")).contains("virtualuniverse"));
        assertFalse(compact(DATA.resolve("advancement/progress/unstableingot.json")).contains("virtualuniverse"));
        String mixin = read(Path.of("src/main/java/com/superbia/mixin/MixinAdvancementOrder.java"));
        assertFalse(mixin.contains("superbia:progress/virtualuniverse"));
        int galaxy = mixin.indexOf("\"superbia:progress/galaxyinjar\"");
        int origin = mixin.indexOf("\"superbia:progress/origincore\"");
        int unstable = mixin.indexOf("\"superbia:progress/unstableingot\"");
        int stable = mixin.indexOf("\"superbia:progress/stableingot\"");
        assertTrue(galaxy >= 0 && origin > galaxy && unstable > origin && stable > unstable,
                "display order must remain galaxyinjar -> origincore -> unstableingot -> stableingot");
    }
}
