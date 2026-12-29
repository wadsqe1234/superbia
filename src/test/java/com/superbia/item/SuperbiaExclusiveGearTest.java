package com.superbia.item;

import com.google.gson.JsonArray;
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

/** Pure-JVM checks for the second batch of 26-only content: the three Superbia-exclusive items. */
class SuperbiaExclusiveGearTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final Path DATA = RES.resolve("data/superbia");
    private static final Path ASSETS = RES.resolve("assets/superbia");
    private static final Set<Integer> ARMOR_SERIES_PALETTE = Set.of(
            0x96F5FF, 0x60E2FF, 0x68769C, 0x4C5775, 0x28304C, 0x1A2034, 0x101422, 0x080A12);
    private static final Set<Integer> GOLD_ACCENTS = Set.of(
            0xFFE066, 0xE9B53E, 0xBC842B, 0x86561C, 0x523211, 0x2E1B09);
    private static final Set<Integer> ALLOWED = union(ARMOR_SERIES_PALETTE, GOLD_ACCENTS);

    private static Set<Integer> union(Set<Integer> a, Set<Integer> b) {
        Set<Integer> out = new HashSet<>(a);
        out.addAll(b);
        return Set.copyOf(out);
    }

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
    void registrationsMaterialsRedNamesAndApiExposeTheThreeItems() throws IOException {
        String items = compact(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertTrue(items.contains("\"superbia_spear\""));
        assertTrue(items.contains("superbiaToolProps(props,\"superbia_spear\").spear(ToolMaterial.NETHERITE,1.15F,1.2F,0.4F,2.5F,9.0F,5.5F,5.1F,8.75F,4.6F).component(DataComponents.REPAIRABLE,(Repairable)null).component(DataComponents.ENCHANTABLE,null)"));
        assertTrue(items.contains("\"superbia_nautilus_armor\""));
        assertTrue(items.contains(".nautilusArmor(ModArmorMaterials.SUPERBIA_NAUTILUS)"));
        assertTrue(items.contains("\"superbia_harness\""));
        assertTrue(items.contains(".component(DataComponents.EQUIPPABLE,superbiaHarnessEquippable())"));
        assertTrue(items.contains("output.accept(SUPERBIA_SPEAR.get());"));
        assertTrue(items.contains("output.accept(SUPERBIA_NAUTILUS_ARMOR.get());"));
        assertTrue(items.contains("output.accept(SUPERBIA_HARNESS.get());"));

        String materials = compact(Path.of("src/main/java/com/superbia/ModArmorMaterials.java"));
        assertTrue(materials.contains("SUPERBIA_NAUTILUS_ASSET"));
        assertTrue(materials.contains("SUPERBIA_HARNESS_ASSET"));
        assertTrue(materials.contains("SUPERBIA_NAUTILUS=newArmorMaterial(37,Map.of(ArmorType.BODY,30),15,SoundEvents.ARMOR_EQUIP_NETHERITE,20.0F,1.0F,SUPERBIA_REPAIR,SUPERBIA_NAUTILUS_ASSET)"));
        assertTrue(materials.contains("SUPERBIA_HARNESS=newArmorMaterial(37,Map.of(ArmorType.BODY,30),15,SoundEvents.HARNESS_EQUIP,20.0F,0.0F,SUPERBIA_REPAIR,SUPERBIA_HARNESS_ASSET)"));

        String names = read(Path.of("src/main/java/com/superbia/event/ItemNames.java"));
        for (String pair : new String[]{
                "red(event, ModItems.SUPERBIA_SPEAR.get(), \"item.superbia.superbia_spear\");",
                "red(event, ModItems.SUPERBIA_NAUTILUS_ARMOR.get(), \"item.superbia.superbia_nautilus_armor\");",
                "red(event, ModItems.SUPERBIA_HARNESS.get(), \"item.superbia.superbia_harness\");"}) {
            assertTrue(names.contains(pair), "missing red name: " + pair);
        }
        String descriptions = read(Path.of("src/main/java/com/superbia/event/ItemDescriptions.java"));
        for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
            assertTrue(descriptions.contains("\"" + id + "\""), "missing ItemDescriptions entry for " + id);
        }
        String api = read(Path.of("src/main/java/com/superbia/api/SuperbiaItems.java"));
        for (String field : new String[]{"SUPERBIA_SPEAR", "SUPERBIA_NAUTILUS_ARMOR", "SUPERBIA_HARNESS"}) {
            assertTrue(api.contains("Supplier<Item> " + field + " = ModItems." + field + "::get;"));
        }
        String contract = read(Path.of("docs/extension-contract.md"));
        assertTrue(contract.contains("37 tools, equipment and utility items"));
        for (String field : new String[]{"SUPERBIA_SPEAR", "SUPERBIA_NAUTILUS_ARMOR", "SUPERBIA_HARNESS"}) {
            assertTrue(contract.contains("`" + field + "`"));
        }
    }

    @Test
    void modelsEquipmentAssetsAndTexturesUseTheApprovedSuperbiaPalette() throws IOException {
        for (String id : new String[]{"superbia_nautilus_armor", "superbia_harness"}) {
            assertEquals("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/" + id + "\"}}",
                    compact(ASSETS.resolve("items/" + id + ".json")));
            assertEquals("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"superbia:item/" + id + "\"}}",
                    compact(ASSETS.resolve("models/item/" + id + ".json")));
        }
        String spearItems = compact(ASSETS.resolve("items/superbia_spear.json"));
        assertTrue(spearItems.contains("\"type\":\"minecraft:select\""));
        assertTrue(spearItems.contains("\"property\":\"minecraft:display_context\""));
        assertTrue(spearItems.contains("\"when\":[\"gui\",\"ground\",\"fixed\",\"on_shelf\"]"));
        assertTrue(spearItems.contains("\"model\":\"superbia:item/superbia_spear\""));
        assertTrue(spearItems.contains("\"fallback\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/superbia_spear_in_hand\"}"));
        assertTrue(spearItems.contains("\"swap_animation_scale\":1.95"));
        assertEquals("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"superbia:item/superbia_spear\"}}",
                compact(ASSETS.resolve("models/item/superbia_spear.json")));
        assertEquals("{\"parent\":\"minecraft:item/spear_in_hand\",\"textures\":{\"layer0\":\"superbia:item/superbia_spear_in_hand\"}}",
                compact(ASSETS.resolve("models/item/superbia_spear_in_hand.json")));

        assertEquals("{\"layers\":{\"nautilus_body\":[{\"texture\":\"superbia:superbia_nautilus\"}]}}",
                compact(ASSETS.resolve("equipment/superbia_nautilus.json")));
        assertEquals("{\"layers\":{\"happy_ghast_body\":[{\"texture\":\"superbia:superbia_harness\"}]}}",
                compact(ASSETS.resolve("equipment/superbia_harness.json")));

        String[][] specs = {
                {"textures/item/superbia_nautilus_armor.png", "16", "16", "152"},
                {"textures/entity/equipment/nautilus_body/superbia_nautilus.png", "128", "128", "1588"},
                {"textures/item/superbia_harness.png", "16", "16", "163"},
                {"textures/entity/equipment/happy_ghast_body/superbia_harness.png", "128", "128", "3515"},
                {"textures/item/superbia_spear.png", "16", "16", "74"},
                {"textures/item/superbia_spear_in_hand.png", "32", "32", "122"}
        };
        for (String[] spec : specs) {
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
                    assertTrue(ALLOWED.contains(rgb),
                            relative + " has off-palette pixel " + Integer.toHexString(rgb) + " at " + x + "," + y);
                    used.add(rgb);
                }
            }
            assertEquals(Integer.parseInt(spec[3]), opaque, relative + " alpha silhouette must match its vanilla base");
            assertTrue(used.size() >= 6, relative + " should mix the Superbia armor/gold palette, got " + used.size());
        }
    }

    @Test
    void overlayMasksCoverFullIconsAndOnlyTheSpearhead() throws IOException {
        for (String id : new String[]{"superbia_nautilus_armor", "superbia_harness"}) {
            BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/" + id + ".png").toFile());
            BufferedImage mask = ImageIO.read(ASSETS.resolve("textures/mask/" + id + "_mask.png").toFile());
            assertEquals(16, mask.getWidth());
            assertEquals(16, mask.getHeight());
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean opaque = (icon.getRGB(x, y) >>> 24) != 0;
                    assertEquals(opaque ? 0xFFFFFFFF : 0, mask.getRGB(x, y), id + " mask at " + x + "," + y);
                }
            }
        }
        checkPartialMask("textures/item/superbia_spear.png", "textures/mask/superbia_spear_head_mask.png", 16, 16, 54);
        checkPartialMask("textures/item/superbia_spear_in_hand.png",
                "textures/mask/superbia_spear_in_hand_head_mask.png", 32, 32, 54);
    }

    private static void checkPartialMask(String iconRel, String maskRel, int width, int height, int expectedCovered)
            throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve(iconRel).toFile());
        BufferedImage mask = ImageIO.read(ASSETS.resolve(maskRel).toFile());
        assertEquals(width, mask.getWidth());
        assertEquals(height, mask.getHeight());
        int covered = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int maskPixel = mask.getRGB(x, y);
                if ((maskPixel >>> 24) == 0) {
                    continue;
                }
                covered++;
                assertEquals(0xFFFFFFFF, maskPixel, maskRel + " must be opaque white at " + x + "," + y);
                assertTrue((icon.getRGB(x, y) >>> 24) != 0, maskRel + " must stay inside the icon silhouette at " + x + "," + y);
                assertTrue(y <= 8, maskRel + " must only cover the spearhead rows, found row " + y);
            }
        }
        assertEquals(expectedCovered, covered, maskRel + " spearhead coverage");
    }

    @Test
    void starfieldOverlaysAndLayersAreWiredForTheNewItems() throws IOException {
        String client = read(Path.of("src/main/java/com/superbia/client/SuperbiaClient.java"));
        assertTrue(client.contains("Map.entry(\"superbia_nautilus_armor\", \"superbia_nautilus_armor_mask\")"));
        assertTrue(client.contains("Map.entry(\"superbia_harness\", \"superbia_harness_mask\")"));
        assertTrue(client.contains("CosmicOverlayItemModel.spearOverlay(spear)"));
        assertTrue(client.contains("new SuperbiaNautilusArmorLayer(nautilus, models)"));
        assertTrue(client.contains("new SuperbiaNautilusArmorLayer(zombieNautilus, models)"));
        assertTrue(client.contains("new SuperbiaHarnessLayer(happyGhast, models)"));

        String model = read(Path.of("src/main/java/com/superbia/client/model/CosmicOverlayItemModel.java"));
        assertTrue(model.contains("SPEAR"));
        assertTrue(model.contains("public static CosmicOverlayItemModel spearOverlay("));
        assertTrue(model.contains("\"superbia:item/superbia_spear\""));
        assertTrue(model.contains("\"superbia:mask/superbia_spear_head_mask\""));
        assertTrue(model.contains("\"superbia:item/superbia_spear_in_hand\""));
        assertTrue(model.contains("\"superbia:mask/superbia_spear_in_hand_head_mask\""));
        assertTrue(model.contains("SPEAR_IN_HAND_TRANSFORMS"));
        assertTrue(model.contains("isSpearInHandContext"));

        String nautilusLayer = compact(Path.of("src/main/java/com/superbia/client/SuperbiaNautilusArmorLayer.java"));
        assertTrue(nautilusLayer.contains("\"textures/entity/equipment/nautilus_body/superbia_nautilus.png\""));
        assertTrue(nautilusLayer.contains("ModelLayers.NAUTILUS_ARMOR"));
        assertTrue(nautilusLayer.contains("ModItems.SUPERBIA_NAUTILUS_ARMOR.get()"));
        assertTrue(nautilusLayer.contains("SuperbiaShaderUniforms.cameraPitch(),0.35F,0.0F,2.0F,0.0F,null,null"));

        String harnessLayer = compact(Path.of("src/main/java/com/superbia/client/SuperbiaHarnessLayer.java"));
        assertTrue(harnessLayer.contains("\"textures/entity/equipment/happy_ghast_body/superbia_harness.png\""));
        assertTrue(harnessLayer.contains("ModelLayers.HAPPY_GHAST_HARNESS"));
        assertTrue(harnessLayer.contains("ModelLayers.HAPPY_GHAST_BABY_HARNESS"));
        assertTrue(harnessLayer.contains("ModItems.SUPERBIA_HARNESS.get()"));
        assertTrue(harnessLayer.contains("SuperbiaShaderUniforms.cameraPitch(),0.35F,0.0F,2.0F,0.0F,null,null"));
    }

    @Test
    void tagsGuideAndLangIncludeTheNewItemsWithoutRecipesYet() throws IOException {
        String freeze = compact(RES.resolve("data/minecraft/tags/item/freeze_immune_wearables.json"));
        assertTrue(freeze.contains("\"superbia:superbia_nautilus_armor\""));
        assertTrue(freeze.contains("\"superbia:superbia_harness\""));
        String immortal = compact(DATA.resolve("tags/item/immortal.json"));
        for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
            assertTrue(immortal.contains("\"superbia:" + id + "\""), "immortal missing " + id);
        }
        String compressor = compact(DATA.resolve("tags/item/compressor_blacklist.json"));
        String harden = compact(DATA.resolve("tags/item/harden.json"));
        for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
            assertTrue(compressor.contains("\"superbia:" + id + "\""), "compressor missing " + id);
            assertFalse(harden.contains("\"superbia:" + id + "\""), "immortal item must stay out of harden: " + id);
        }
        assertTrue(compact(DATA.resolve("tags/item/anti_disarm.json")).contains("\"superbia:superbia_spear\""));
        assertTrue(compact(RES.resolve("data/minecraft/tags/item/spears.json")).contains("\"superbia:superbia_spear\""));
        assertTrue(compact(RES.resolve("data/minecraft/tags/item/harnesses.json")).contains("\"superbia:superbia_harness\""));

        // The shared Superbia animal-armor ability checks must include the two new animal armors.
        String abilities = compact(Path.of("src/main/java/com/superbia/event/ArmorAbilities.java"));
        assertTrue(abilities.contains("body.is(ModItems.SUPERBIA_NAUTILUS_ARMOR.get())"));
        assertTrue(abilities.contains("body.is(ModItems.SUPERBIA_HARNESS.get())"));
        String guard = compact(Path.of("src/main/java/com/superbia/event/SuperbiaAnimalArmorGuard.java"));
        assertTrue(guard.contains("bodyArmor.is(ModItems.SUPERBIA_NAUTILUS_ARMOR.get())"));
        assertTrue(guard.contains("bodyArmor.is(ModItems.SUPERBIA_HARNESS.get())"));

        JsonObject equipment = json(DATA.resolve("guidebook/equipment.json"));
        JsonObject tools = entry(equipment, "superbia_tools");
        JsonObject gear = entry(equipment, "superbia_gear");
        List<String> toolItems = strings(tools.getAsJsonArray("items"));
        List<String> toolRecipes = strings(tools.getAsJsonArray("recipes"));
        List<String> gearItems = strings(gear.getAsJsonArray("items"));
        List<String> gearRecipes = strings(gear.getAsJsonArray("recipes"));
        assertTrue(toolItems.contains("superbia:superbia_spear"));
        assertFalse(toolRecipes.contains("superbia:superbia_spear"), "no recipe yet for superbia_spear");
        assertTrue(gearItems.contains("superbia:superbia_nautilus_armor"));
        assertTrue(gearItems.contains("superbia:superbia_harness"));
        assertFalse(gearRecipes.contains("superbia:superbia_nautilus_armor"), "no recipe yet for superbia_nautilus_armor");
        assertFalse(gearRecipes.contains("superbia:superbia_harness"), "no recipe yet for superbia_harness");

        for (String lang : new String[]{"zh_cn.json", "en_us.json"}) {
            JsonObject text = json(ASSETS.resolve("lang/" + lang));
            assertEquals(457, text.size(), lang + " key count");
            for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
                assertTrue(text.has("item.superbia." + id), lang + " missing name for " + id);
                assertTrue(text.has("item.superbia." + id + ".desc"), lang + " missing desc for " + id);
            }
        }
        String zh = read(ASSETS.resolve("lang/zh_cn.json"));
        String en = read(ASSETS.resolve("lang/en_us.json"));
        assertTrue(zh.contains("\"item.superbia.superbia_spear\": \"维度裂隙之矛\""));
        assertTrue(zh.contains("\"item.superbia.superbia_nautilus_armor\": \"渊海挽歌鹦鹉螺铠\""));
        assertTrue(zh.contains("\"item.superbia.superbia_harness\": \"畅游银河挽具\""));
        assertTrue(en.contains("\"item.superbia.superbia_spear\": \"Dimensional Rift Spear\""));
        assertTrue(en.contains("\"item.superbia.superbia_nautilus_armor\": \"Abyssal Elegy Nautilus Armor\""));
        assertTrue(en.contains("\"item.superbia.superbia_harness\": \"Galaxy Roamer Harness\""));
        assertTrue(zh.contains("维度裂隙之矛：拥有惊人的攻速与无限耐久"));
        assertTrue(en.contains("Dimensional Rift Spear: remarkable attack speed and infinite durability"));
        assertTrue(zh.contains("渊海挽歌鹦鹉螺铠与畅游银河挽具"));
        assertTrue(en.contains("Abyssal Elegy Nautilus Armor and Galaxy Roamer Harness"));
        assertFalse(json(ASSETS.resolve("lang/zh_cn.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("人造基岩矛"),
                "Artificial Bedrock Spear guide line must be removed");
        assertFalse(json(ASSETS.resolve("lang/en_us.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("Artificial Bedrock Spear"),
                "Artificial Bedrock Spear guide line must be removed");

        try (var stream = Files.list(DATA.resolve("recipe"))) {
            for (Path recipe : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                String content = compact(recipe);
                for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
                    assertFalse(content.contains("\"result\":{\"id\":\"superbia:" + id + "\""),
                            "no recipe should exist for " + id + " in this round");
                }
            }
        }
    }

    private static JsonObject entry(JsonObject equipment, String id) {
        for (JsonElement element : equipment.getAsJsonArray("entries")) {
            JsonObject entry = element.getAsJsonObject();
            if (id.equals(entry.get("id").getAsString())) {
                return entry;
            }
        }
        throw new AssertionError("missing guide entry " + id);
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array) {
            values.add(element.getAsString());
        }
        return values;
    }
}
