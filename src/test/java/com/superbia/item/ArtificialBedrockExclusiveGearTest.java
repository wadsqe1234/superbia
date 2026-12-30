package com.superbia.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the first batch of 26-only Artificial Bedrock gear. */
class ArtificialBedrockExclusiveGearTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path DATA = RES.resolve("data/superbia");
    private static final Path ASSETS = RES.resolve("assets/superbia");
    private static final Set<Integer> BEDROCK_RAMP = Set.of(
            0x1C1C1E, 0x2E2E30, 0x424244, 0x58585A, 0x6E6E70, 0x868688, 0xA2A2A4, 0xC4C4C6);
    /** Oxblood leather accents on the v2 harness icon / worn texture (saddle, straps, undercoat). */
    private static final Set<Integer> HARNESS_LEATHER = Set.of(
            0xC47A52, 0xA94A30, 0x7F3525, 0x5D241A, 0x3F1610, 0x250B07);
    /** Icy goggle glass kept from the vanilla harness textures. */
    private static final Set<Integer> HARNESS_GOGGLE_GLASS = Set.of(
            0xD0EAE9, 0xA8D0D9, 0x8BC1CD, 0x6D98A1, 0x6F9AA4, 0x577A81, 0xFFFFFF);
    private static final Set<Integer> HARNESS_PALETTE = union(BEDROCK_RAMP,
            union(HARNESS_LEATHER, HARNESS_GOGGLE_GLASS));

    private static Set<Integer> union(Set<Integer> a, Set<Integer> b) {
        Set<Integer> out = new HashSet<>(a);
        out.addAll(b);
        return Set.copyOf(out);
    }
    private static final List<String> VANILLA_HARNESSES = List.of(
            "minecraft:white_harness", "minecraft:orange_harness", "minecraft:magenta_harness",
            "minecraft:light_blue_harness", "minecraft:yellow_harness", "minecraft:lime_harness",
            "minecraft:pink_harness", "minecraft:gray_harness", "minecraft:light_gray_harness",
            "minecraft:cyan_harness", "minecraft:purple_harness", "minecraft:blue_harness",
            "minecraft:brown_harness", "minecraft:green_harness", "minecraft:red_harness",
            "minecraft:black_harness");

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
    void registrationsMaterialsAndApiExposeTheThreeExclusiveItems() throws IOException {
        String items = compact(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertTrue(items.contains("\"artificial_bedrock_spear\""));
        assertTrue(items.contains(".spear(ModTiers.ARTIFICIAL_BEDROCK_SPEAR,1.15F,1.4F,0.35F,2.5F,9.0F,5.5F,5.1F,8.75F,4.6F)"));
        assertTrue(items.contains("\"artificial_bedrock_nautilus_armor\""));
        assertTrue(items.contains(".nautilusArmor(ModArmorMaterials.ARTIFICIAL_BEDROCK_NAUTILUS)"));
        assertTrue(items.contains("\"artificial_bedrock_harness\""));
        assertTrue(items.contains(".component(DataComponents.EQUIPPABLE,artificialBedrockHarnessEquippable())"));
        assertTrue(items.contains("output.accept(ARTIFICIAL_BEDROCK_SPEAR.get());"));
        assertTrue(items.contains("output.accept(ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR.get());"));
        assertTrue(items.contains("output.accept(ARTIFICIAL_BEDROCK_HARNESS.get());"));

        String materials = compact(Path.of("src/main/java/com/superbia/ModArmorMaterials.java"));
        assertTrue(materials.contains("ARTIFICIAL_BEDROCK_NAUTILUS_ASSET"));
        assertTrue(materials.contains("ARTIFICIAL_BEDROCK_HARNESS_ASSET"));
        assertTrue(materials.contains("ARTIFICIAL_BEDROCK_NAUTILUS=newArmorMaterial(99,Map.of(ArmorType.BODY,20),20,SoundEvents.ARMOR_EQUIP_NAUTILUS,6.0F,0.2F,ARTIFICIAL_BEDROCK_REPAIR,ARTIFICIAL_BEDROCK_NAUTILUS_ASSET)"));
        assertTrue(materials.contains("ARTIFICIAL_BEDROCK_HARNESS=newArmorMaterial(99,Map.of(ArmorType.BODY,20),20,SoundEvents.HARNESS_EQUIP,6.0F,0.0F,ARTIFICIAL_BEDROCK_REPAIR,ARTIFICIAL_BEDROCK_HARNESS_ASSET)"));

        String tiers = compact(Path.of("src/main/java/com/superbia/ModTiers.java"));
        assertTrue(tiers.contains("ARTIFICIAL_BEDROCK_SPEAR=newToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL,1561*3,9.5F,9.0F,20,ARTIFICIAL_BEDROCK_TOOL_MATERIALS)"));

        String descriptions = read(Path.of("src/main/java/com/superbia/event/ItemDescriptions.java"));
        for (String id : new String[]{"artificial_bedrock_spear", "artificial_bedrock_nautilus_armor",
                "artificial_bedrock_harness"}) {
            assertTrue(descriptions.contains("\"" + id + "\""), "missing ItemDescriptions entry for " + id);
        }
        String api = read(Path.of("src/main/java/com/superbia/api/SuperbiaItems.java"));
        for (String field : new String[]{"ARTIFICIAL_BEDROCK_SPEAR", "ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR",
                "ARTIFICIAL_BEDROCK_HARNESS"}) {
            assertTrue(api.contains("Supplier<Item> " + field + " = ModItems." + field + "::get;"));
        }
        String contract = read(Path.of("docs/extension-contract.md"));
        assertTrue(contract.contains("37 tools, equipment and utility items"));
        for (String field : new String[]{"ARTIFICIAL_BEDROCK_SPEAR", "ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR",
                "ARTIFICIAL_BEDROCK_HARNESS"}) {
            assertTrue(contract.contains("`" + field + "`"));
        }
    }

    @Test
    void smithingRecipesUseTheArtificialBedrockTemplateAndCorrectBases() throws IOException {
        JsonObject spear = json(DATA.resolve("recipe/artificial_bedrock_spear_smithing.json"));
        assertSmithing(spear, "superbia:artificial_bedrock_spear");
        assertEquals("minecraft:diamond_spear", spear.get("base").getAsString());

        JsonObject nautilus = json(DATA.resolve("recipe/artificial_bedrock_nautilus_armor_smithing.json"));
        assertSmithing(nautilus, "superbia:artificial_bedrock_nautilus_armor");
        assertEquals("minecraft:diamond_nautilus_armor", nautilus.get("base").getAsString());

        JsonObject harness = json(DATA.resolve("recipe/artificial_bedrock_harness_smithing.json"));
        assertSmithing(harness, "superbia:artificial_bedrock_harness");
        assertTrue(harness.get("base").isJsonArray(), "harness base must enumerate all 16 vanilla colors");
        List<String> bases = new ArrayList<>();
        for (JsonElement element : harness.getAsJsonArray("base")) {
            bases.add(element.getAsString());
        }
        assertEquals(VANILLA_HARNESSES, bases);
        assertFalse(bases.contains("superbia:artificial_bedrock_harness"),
                "the upgraded harness must not be a base for itself");
    }

    private static void assertSmithing(JsonObject recipe, String resultId) {
        assertEquals("minecraft:smithing_transform", recipe.get("type").getAsString());
        assertEquals("superbia:artificial_bedrock_smithing_template", recipe.get("template").getAsString());
        assertEquals("superbia:artificial_bedrock", recipe.get("addition").getAsString());
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals(resultId, result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }

    @Test
    void itemDefinitionsModelsAndEquipmentAssetsUseDedicatedTextures() throws IOException {
        for (String id : new String[]{"artificial_bedrock_nautilus_armor", "artificial_bedrock_harness"}) {
            assertEquals("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/" + id + "\"}}",
                    compact(ASSETS.resolve("items/" + id + ".json")));
            assertEquals("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"superbia:item/" + id + "\"}}",
                    compact(ASSETS.resolve("models/item/" + id + ".json")));
        }

        String spearItems = compact(ASSETS.resolve("items/artificial_bedrock_spear.json"));
        assertTrue(spearItems.contains("\"type\":\"minecraft:select\""));
        assertTrue(spearItems.contains("\"property\":\"minecraft:display_context\""));
        assertTrue(spearItems.contains("\"when\":[\"gui\",\"ground\",\"fixed\",\"on_shelf\"]"));
        assertTrue(spearItems.contains("\"model\":\"superbia:item/artificial_bedrock_spear\""));
        assertTrue(spearItems.contains("\"fallback\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/artificial_bedrock_spear_in_hand\"}"));
        assertTrue(spearItems.contains("\"swap_animation_scale\":1.95"));
        assertEquals("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"superbia:item/artificial_bedrock_spear\"}}",
                compact(ASSETS.resolve("models/item/artificial_bedrock_spear.json")));
        assertEquals("{\"parent\":\"minecraft:item/spear_in_hand\",\"textures\":{\"layer0\":\"superbia:item/artificial_bedrock_spear_in_hand\"}}",
                compact(ASSETS.resolve("models/item/artificial_bedrock_spear_in_hand.json")));

        assertEquals("{\"layers\":{\"nautilus_body\":[{\"texture\":\"superbia:artificial_bedrock\"}]}}",
                compact(ASSETS.resolve("equipment/artificial_bedrock_nautilus.json")));
        assertEquals("{\"layers\":{\"happy_ghast_body\":[{\"texture\":\"superbia:artificial_bedrock_harness\"}]}}",
                compact(ASSETS.resolve("equipment/artificial_bedrock_harness.json")));
    }

    @Test
    void texturesMatchVanillaSilhouettesAndUseTheApprovedPalettes() throws IOException {
        // Nautilus armor and both spear textures stay strictly on the 8-step Artificial Bedrock grey ramp.
        String[][] bedrockSpecs = {
                {"textures/item/artificial_bedrock_nautilus_armor.png", "16", "16", "152"},
                {"textures/entity/equipment/nautilus_body/artificial_bedrock.png", "128", "128", "1588"},
                {"textures/item/artificial_bedrock_spear.png", "16", "16", "74"},
                {"textures/item/artificial_bedrock_spear_in_hand.png", "32", "32", "122"}
        };
        for (String[] spec : bedrockSpecs) {
            String relative = spec[0];
            BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
            assertEquals(Integer.parseInt(spec[1]), image.getWidth(), relative + " width");
            assertEquals(Integer.parseInt(spec[2]), image.getHeight(), relative + " height");
            Set<Integer> used = new HashSet<>();
            int opaque = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = image.getRGB(x, y);
                    if ((argb >>> 24) == 0) {
                        continue;
                    }
                    opaque++;
                    int rgb = argb & 0xFFFFFF;
                    assertTrue(BEDROCK_RAMP.contains(rgb),
                            relative + " has off-ramp pixel " + Integer.toHexString(rgb) + " at " + x + "," + y);
                    used.add(rgb);
                }
            }
            assertEquals(Integer.parseInt(spec[3]), opaque, relative + " alpha silhouette must match its vanilla base");
            assertTrue(used.size() >= 6, relative + " should use at least 6 bedrock grey steps, got " + used.size());
        }

        // v2 harness direction (approved): mottled bedrock stone side panels + oxblood leather saddle/straps
        // + bedrock-grey hardware + icy goggle glass. Icon and worn entity texture must both clearly carry
        // all three material families instead of a single flat grey ramp.
        checkHarness("textures/item/artificial_bedrock_harness.png", 16, 16, 163, 45, 90);
        checkHarness("textures/entity/equipment/happy_ghast_body/artificial_bedrock_harness.png", 128, 128, 3515, 1200, 1500);
    }

    private static void checkHarness(String relative, int width, int height, int opaquePixels,
                                     int minStonePixels, int minLeatherPixels) throws IOException {
        BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
        assertEquals(width, image.getWidth(), relative + " width");
        assertEquals(height, image.getHeight(), relative + " height");
        int opaque = 0;
        int stone = 0;
        int leather = 0;
        int glass = 0;
        Set<Integer> stoneSteps = new HashSet<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) == 0) {
                    continue;
                }
                opaque++;
                int rgb = argb & 0xFFFFFF;
                assertTrue(HARNESS_PALETTE.contains(rgb),
                        relative + " has off-palette pixel " + Integer.toHexString(rgb) + " at " + x + "," + y);
                if (BEDROCK_RAMP.contains(rgb)) {
                    stone++;
                    stoneSteps.add(rgb);
                } else if (HARNESS_LEATHER.contains(rgb)) {
                    leather++;
                } else {
                    glass++;
                }
            }
        }
        assertEquals(opaquePixels, opaque, relative + " alpha silhouette must match its vanilla base");
        assertTrue(stone >= minStonePixels, relative + " should keep bedrock stone regions, got " + stone + " px");
        assertTrue(stoneSteps.size() >= 4, relative + " stone regions should mix several bedrock steps");
        assertTrue(leather >= minLeatherPixels, relative + " should keep oxblood leather saddle/straps, got " + leather + " px");
        assertTrue(glass > 0, relative + " should keep icy goggle glass pixels");
    }

    @Test
    void spearUsesAllEightBedrockStepsWithADarkShaftAndRichSpearhead() throws IOException {
        for (String relative : new String[]{
                "textures/item/artificial_bedrock_spear.png",
                "textures/item/artificial_bedrock_spear_in_hand.png"}) {
            BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
            Set<Integer> used = new HashSet<>();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = image.getRGB(x, y);
                    if ((argb >>> 24) != 0) {
                        int rgb = argb & 0xFFFFFF;
                        assertTrue(BEDROCK_RAMP.contains(rgb), relative + " off-ramp " + Integer.toHexString(rgb));
                        used.add(rgb);
                    }
                }
            }
            assertEquals(BEDROCK_RAMP, used, relative + " should use all 8 bedrock steps for shading range");
        }
        // GUI spear: rows 9..15 are pure shaft (dark steps only); rows 0..6 are the spearhead body.
        BufferedImage gui = ImageIO.read(ASSETS.resolve("textures/item/artificial_bedrock_spear.png").toFile());
        double maxShaftLum = 0.0;
        double maxHeadLum = 0.0;
        double minHeadLum = 255.0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int argb = gui.getRGB(x, y);
                if ((argb >>> 24) == 0) {
                    continue;
                }
                int rgb = argb & 0xFFFFFF;
                double lum = 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
                if (y >= 9) {
                    maxShaftLum = Math.max(maxShaftLum, lum);
                } else if (y <= 6) {
                    maxHeadLum = Math.max(maxHeadLum, lum);
                    minHeadLum = Math.min(minHeadLum, lum);
                }
            }
        }
        assertTrue(maxShaftLum <= 100.0, "shaft should stay on the dark bedrock steps, brightest was " + maxShaftLum);
        assertTrue(maxHeadLum >= 190.0, "spearhead should carry a bright highlight ridge, brightest was " + maxHeadLum);
        assertTrue(maxHeadLum - minHeadLum >= 120.0,
                "spearhead should span light facets to dark outline, span was " + (maxHeadLum - minHeadLum));
    }

    @Test
    void tagsGuidebookAndLangExposeTheNewGearAndHarnessStaysUndyeable() throws IOException {
        assertTrue(compact(RES.resolve("data/minecraft/tags/item/spears.json")).contains("\"superbia:artificial_bedrock_spear\""));
        assertTrue(compact(RES.resolve("data/minecraft/tags/item/harnesses.json")).contains("\"superbia:artificial_bedrock_harness\""));
        for (String tag : new String[]{"compressor_blacklist.json", "harden.json"}) {
            String content = compact(DATA.resolve("tags/item/" + tag));
            for (String id : new String[]{"artificial_bedrock_spear", "artificial_bedrock_nautilus_armor",
                    "artificial_bedrock_harness"}) {
                assertTrue(content.contains("\"superbia:" + id + "\""), tag + " missing " + id);
            }
        }
        String guide = compact(DATA.resolve("guidebook/equipment.json"));
        for (String id : new String[]{"artificial_bedrock_spear", "artificial_bedrock_nautilus_armor",
                "artificial_bedrock_harness", "artificial_bedrock_spear_smithing",
                "artificial_bedrock_nautilus_armor_smithing", "artificial_bedrock_harness_smithing"}) {
            assertTrue(guide.contains("\"superbia:" + id + "\""), "equipment guide missing " + id);
        }

        for (String lang : new String[]{"zh_cn.json", "en_us.json"}) {
            JsonObject text = json(ASSETS.resolve("lang/" + lang));
            assertEquals(462, text.size(), lang + " key count (451 + 6 Superbia-exclusive item keys + 2 JEI recipe keys + massive tooltip + rift spear death message + chestplate elytra tooltip)");
            for (String id : new String[]{"artificial_bedrock_spear", "artificial_bedrock_nautilus_armor",
                    "artificial_bedrock_harness"}) {
                assertTrue(text.has("item.superbia." + id), lang + " missing name for " + id);
                assertTrue(text.has("item.superbia." + id + ".desc"), lang + " missing desc for " + id);
            }
        }
        String zh = read(ASSETS.resolve("lang/zh_cn.json"));
        String en = read(ASSETS.resolve("lang/en_us.json"));
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_spear\": \"人造基岩矛\""));
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_nautilus_armor\": \"人造基岩鹦鹉螺铠\""));
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_harness\": \"人造基岩挽具\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_spear\": \"Artificial Bedrock Spear\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_nautilus_armor\": \"Artificial Bedrock Nautilus Armor\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_harness\": \"Artificial Bedrock Harness\""));
        assertFalse(json(ASSETS.resolve("lang/zh_cn.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("人造基岩矛"),
                "the Artificial Bedrock Spear has no dedicated guide description");
        assertFalse(json(ASSETS.resolve("lang/en_us.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("Artificial Bedrock Spear"),
                "the Artificial Bedrock Spear has no dedicated guide description");
        assertTrue(zh.contains("所有人造基岩动物铠甲都拥有较高的防护属性和无限的耐久度。"));
        assertTrue(en.contains("All Artificial Bedrock animal armors have high protection and infinite durability."));
        assertFalse(zh.contains("无法染色"), "the guide now uses the shared condensed animal-armor paragraph");
        assertFalse(en.contains("cannot be dyed"), "the guide now uses the shared condensed animal-armor paragraph");

        int harnessResults = 0;
        try (var stream = Files.list(DATA.resolve("recipe"))) {
            for (Path recipe : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                String content = compact(recipe);
                if (content.contains("\"result\":{\"id\":\"superbia:artificial_bedrock_harness\"")) {
                    harnessResults++;
                }
                assertFalse(content.contains("crafting_shapeless") && content.contains("artificial_bedrock_harness"),
                        "no shapeless dye recipe may target the artificial bedrock harness");
            }
        }
        assertEquals(1, harnessResults, "only the smithing recipe may produce the artificial bedrock harness");
    }
}
