package com.superbia.item;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM asset/tag checks for Starflow Horse Armor and Stellar Hunter Wolf Armor. */
class SuperbiaMountArmorAssetTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/superbia");
    private static final Path TAGS = Path.of("src/main/resources/data/superbia/tags/item");
    private static final Set<Integer> INGOT_PALETTE = Set.of(0x1C223A, 0x3A446A, 0x6876A8, 0x94A0C4);
    /**
     * Palette sampled from the Superbia player-armor icons (helmet / chestplate / leggings / boots):
     * ink navy body, slate-blue bevels and cyan glow highlights. Used by the v2 mount-armor icons.
     */
    private static final Set<Integer> ARMOR_SERIES_PALETTE = Set.of(
            0x96F5FF, 0x60E2FF, 0x68769C, 0x4C5775, 0x28304C, 0x1A2034, 0x101422, 0x080A12);
    /** Gold saddle (horse) / bronze undercoat (wolf) / golden claw tips. */
    private static final Set<Integer> GOLD_ACCENTS = Set.of(
            0xFFE066, 0xE9B53E, 0xBC842B, 0x86561C, 0x523211, 0x2E1B09);
    private static final Set<Integer> ICON_PALETTE = union(ARMOR_SERIES_PALETTE, GOLD_ACCENTS);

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

    private static Set<String> jsonStrings(String json) {
        Set<String> values = new HashSet<>();
        for (String part : json.split("\"")) {
            values.add(part);
        }
        return values;
    }

    @Test
    void modelsPointAtTheirOwnTextures() throws IOException {
        for (String id : new String[]{"superbia_horse_armor", "superbia_wolf_armor"}) {
            String model = compact(ASSETS.resolve("models/item/" + id + ".json"));
            assertEquals("{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"superbia:item/" + id + "\"}}", model);
            String definition = compact(ASSETS.resolve("items/" + id + ".json"));
            assertEquals("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/" + id + "\"}}", definition);
        }
    }

    @Test
    void equipmentAssetsUseTheDedicatedArmorLayerTextures() throws IOException {
        assertEquals("{\"layers\":{\"horse_body\":[{\"texture\":\"superbia:superbia_horse\"}]}}",
                compact(ASSETS.resolve("equipment/superbia_horse.json")));
        assertEquals("{\"layers\":{\"wolf_body\":[{\"texture\":\"superbia:superbia_wolf\"}]}}",
                compact(ASSETS.resolve("equipment/superbia_wolf.json")));
    }

    @Test
    void iconsAndEntityTexturesUseTheArmorSeriesPaletteWithGoldAccents() throws IOException {
        BufferedImage ingot = ImageIO.read(ASSETS.resolve("textures/item/superbia_ingot.png").toFile());
        Set<Integer> actualIngot = new HashSet<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int argb = ingot.getRGB(x, y);
                if ((argb >>> 24) != 0) {
                    actualIngot.add(argb & 0xFFFFFF);
                }
            }
        }
        assertEquals(INGOT_PALETTE, actualIngot, "Superbia ingot frame-0 palette source");
        // v2 icons: armor plates use the player-armor series palette (ink navy + slate + cyan glow),
        // the saddle / undercoat / claw tips use the gold accent ramp.
        check("textures/item/superbia_horse_armor.png", 16, 16, 89, ICON_PALETTE);
        check("textures/item/superbia_wolf_armor.png", 16, 16, 74, ICON_PALETTE);
        // Worn mount textures were repainted in the same direction: armor plates use the player-armor
        // series palette (ink navy + slate + cyan glow) and the saddle / harness / undercoat / claws
        // use the gold accent ramp. Alpha silhouettes still match the vanilla UV bases.
        check("textures/entity/equipment/horse_body/superbia_horse.png", 64, 64, 1197, ICON_PALETTE);
        check("textures/entity/equipment/wolf_body/superbia_wolf.png", 64, 32, 368, ICON_PALETTE);
    }

    @Test
    void starArmorTexturesMixInkSlateAndCyanGlowFromTheSeriesArmorPalette() throws IOException {
        for (String relative : new String[]{
                "textures/item/superbia_horse_armor.png",
                "textures/item/superbia_wolf_armor.png",
                "textures/entity/equipment/horse_body/superbia_horse.png",
                "textures/entity/equipment/wolf_body/superbia_wolf.png"}) {
            BufferedImage sheet = ImageIO.read(ASSETS.resolve(relative).toFile());
            Set<Integer> seriesSteps = new HashSet<>();
            int cyanGlow = 0;
            int gold = 0;
            for (int y = 0; y < sheet.getHeight(); y++) {
                for (int x = 0; x < sheet.getWidth(); x++) {
                    int argb = sheet.getRGB(x, y);
                    if ((argb >>> 24) == 0) {
                        continue;
                    }
                    int rgb = argb & 0xFFFFFF;
                    if (ARMOR_SERIES_PALETTE.contains(rgb)) {
                        seriesSteps.add(rgb);
                        if (rgb == 0x96F5FF || rgb == 0x60E2FF) {
                            cyanGlow++;
                        }
                    } else if (GOLD_ACCENTS.contains(rgb)) {
                        gold++;
                    } else {
                        assertTrue(false, relative + " has off-series colour " + Integer.toHexString(rgb));
                    }
                }
            }
            assertTrue(seriesSteps.size() >= 5,
                    relative + " should layer navy, slate and cyan series steps, found " + seriesSteps.size());
            assertTrue(cyanGlow >= 4, relative + " should keep visible cyan glow highlights, found " + cyanGlow);
            assertTrue(gold >= 4, relative + " should keep its gold accents, found " + gold);
        }
    }

    @Test
    void horseIconSaddleIsGoldAndSitsAgainstAnArmorSeriesPlate() throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/superbia_horse_armor.png").toFile());
        for (int y = 8; y <= 12; y++) {
            for (int x = 5; x <= 8; x++) {
                int rgb = icon.getRGB(x, y) & 0xFFFFFF;
                assertTrue(GOLD_ACCENTS.contains(rgb),
                        "saddle pixel " + x + "," + y + " should use the approved gold accent ramp");
            }
        }
        // Shoulder plate beside the saddle must come from the Superbia armor-series palette, never gold.
        int plate = icon.getRGB(10, 10) & 0xFFFFFF;
        assertTrue(ARMOR_SERIES_PALETTE.contains(plate) && !GOLD_ACCENTS.contains(plate),
                "adjacent armor plate should use the Superbia armor-series colours, not the saddle gold");
    }

    @Test
    void bothSuperbiaAnimalArmorsJoinTheVanillaFreezeImmuneWearableTag() throws IOException {
        String tag = read(Path.of("src/main/resources/data/minecraft/tags/item/freeze_immune_wearables.json"));
        assertTrue(tag.contains("superbia:superbia_horse_armor"));
        assertTrue(tag.contains("superbia:superbia_wolf_armor"));
        assertTrue(tag.contains("superbia:superbia_nautilus_armor"));
        assertTrue(tag.contains("superbia:superbia_harness"));
        // Artificial Bedrock animal armors were not requested to be freeze immune.
        assertFalse(tag.contains("superbia:artificial_bedrock_horse_armor"));
        assertFalse(tag.contains("superbia:artificial_bedrock_wolf_armor"));
    }

    @Test
    void bothSuperbiaAnimalArmorsAreImmortalTagged() throws IOException {
        Set<String> immortal = jsonStrings(read(TAGS.resolve("immortal.json")));
        assertTrue(immortal.contains("superbia:superbia_horse_armor"));
        assertTrue(immortal.contains("superbia:superbia_wolf_armor"));
        assertTrue(immortal.contains("superbia:superbia_nautilus_armor"));
        assertTrue(immortal.contains("superbia:superbia_harness"));
    }

    @Test
    void newAnimalArmorsFollowTheDefaultItemTagRules() throws IOException {
        Set<String> compressor = jsonStrings(read(TAGS.resolve("compressor_blacklist.json")));
        Set<String> harden = jsonStrings(read(TAGS.resolve("harden.json")));
        for (String id : new String[]{"artificial_bedrock_horse_armor", "artificial_bedrock_wolf_armor",
                "superbia_horse_armor", "superbia_wolf_armor", "superbia_nautilus_armor", "superbia_harness"}) {
            assertTrue(compressor.contains("superbia:" + id), id + " must be in compressor_blacklist");
        }
        assertTrue(harden.contains("superbia:artificial_bedrock_horse_armor"));
        assertTrue(harden.contains("superbia:artificial_bedrock_wolf_armor"));
        // immortal is the complete upgrade of harden; the two Superbia armors are immortal and stay out of harden.
        assertFalse(harden.contains("superbia:superbia_horse_armor"));
        assertFalse(harden.contains("superbia:superbia_wolf_armor"));
        assertFalse(harden.contains("superbia:superbia_nautilus_armor"));
        assertFalse(harden.contains("superbia:superbia_harness"));
    }

    @Test
    void prideTableRecipesMatchTheSuppliedFiveByFiveGrids() throws IOException {
        Path recipes = Path.of("src/main/resources/data/superbia/recipe");
        String horse = Files.readString(recipes.resolve("superbia_horse_armor.json"), StandardCharsets.UTF_8)
                .replace("\r", "");
        assertTrue(horse.contains("\"type\": \"superbia:pride_crafting_table\""));
        for (String row : new String[]{"\"G   G\"", "\"GTDTG\"", "\"GTBTG\""}) {
            assertTrue(horse.contains(row), "horse pattern row " + row);
        }
        assertEquals(2, horse.split("\"GTDTG\"", -1).length - 1, "two GTDTG rows");
        assertTrue(horse.contains("\"B\": \"superbia:artificial_bedrock_horse_armor\""));
        assertTrue(horse.contains("\"T\": \"superbia:superbia_ingot\""));
        assertTrue(horse.contains("\"D\": \"superbia:artificial_dark_matter\""));
        assertTrue(horse.contains("\"G\": \"superbia:galaxy_in_jar\""));
        assertTrue(horse.contains("\"id\": \"superbia:superbia_horse_armor\""));
        assertTrue(horse.contains("\"count\": 1"));

        String wolf = Files.readString(recipes.resolve("superbia_wolf_armor.json"), StandardCharsets.UTF_8)
                .replace("\r", "");
        assertTrue(wolf.contains("\"type\": \"superbia:pride_crafting_table\""));
        for (String row : new String[]{"\"G    \"", "\"GT  G\"", "\"GTBTG\"", "\"GT TG\"", "\"G   G\""}) {
            assertTrue(wolf.contains(row), "wolf pattern row " + row);
        }
        assertTrue(wolf.contains("\"B\": \"superbia:artificial_bedrock_wolf_armor\""));
        assertTrue(wolf.contains("\"T\": \"superbia:superbia_ingot\""));
        assertTrue(wolf.contains("\"G\": \"superbia:galaxy_in_jar\""));
        // The supplied wolf grid defines D but contains no D cell, so the recipe intentionally has no D key.
        assertFalse(wolf.contains("\"D\":"), "wolf grid as supplied uses no D ingredient");
        assertTrue(wolf.contains("\"id\": \"superbia:superbia_wolf_armor\""));
        assertTrue(wolf.contains("\"count\": 1"));
    }

    @Test
    void superbiaAnimalArmorsAreTheLastCreativeTabEntriesAfterTheSuperbiaArmorSet() throws IOException {
        String source = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        int boots = source.indexOf("output.accept(SUPERBIA_BOOTS.get());");
        int horse = source.indexOf("output.accept(SUPERBIA_HORSE_ARMOR.get());");
        int wolf = source.indexOf("output.accept(SUPERBIA_WOLF_ARMOR.get());");
        int nautilus = source.indexOf("output.accept(SUPERBIA_NAUTILUS_ARMOR.get());");
        int harness = source.indexOf("output.accept(SUPERBIA_HARNESS.get());");
        assertTrue(boots >= 0 && horse > boots && wolf > horse && nautilus > wolf && harness > nautilus,
                "order: boots < horse < wolf < nautilus < harness");
        assertEquals(harness, source.lastIndexOf("output.accept("), "harness must be the final creative-tab entry");
        // Artificial Bedrock animal armors sit directly after the Artificial Bedrock armor set.
        int artBoots = source.indexOf("output.accept(ARTIFICIAL_BEDROCK_BOOTS.get());");
        int artHorse = source.indexOf("output.accept(ARTIFICIAL_BEDROCK_HORSE_ARMOR.get());");
        int artWolf = source.indexOf("output.accept(ARTIFICIAL_BEDROCK_WOLF_ARMOR.get());");
        assertTrue(artBoots >= 0 && artHorse > artBoots && artWolf > artHorse, "order: art boots < art horse < art wolf");
    }

    @Test
    void guiStarMasksCoverExactlyTheIconSilhouettesForTheCosmicOverlay() throws IOException {
        for (String id : new String[]{"superbia_horse_armor", "superbia_wolf_armor",
                "superbia_nautilus_armor", "superbia_harness"}) {
            BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/" + id + ".png").toFile());
            BufferedImage mask = ImageIO.read(ASSETS.resolve("textures/mask/" + id + "_mask.png").toFile());
            assertEquals(16, mask.getWidth(), id + " mask width");
            assertEquals(16, mask.getHeight(), id + " mask height");
            int covered = 0;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean iconPixel = (icon.getRGB(x, y) >>> 24) != 0;
                    int maskPixel = mask.getRGB(x, y);
                    if (iconPixel) {
                        assertEquals(0xFFFFFFFF, maskPixel, id + " mask must be opaque white on icon pixels");
                        covered++;
                    } else {
                        assertEquals(0, maskPixel >>> 24, id + " mask must be transparent outside the icon");
                    }
                }
            }
            int expected = switch (id) {
                case "superbia_horse_armor" -> 89;
                case "superbia_wolf_armor" -> 74;
                case "superbia_nautilus_armor" -> 152;
                case "superbia_harness" -> 163;
                default -> throw new IllegalStateException(id);
            };
            assertEquals(expected, covered, id + " silhouette coverage");
        }
    }

    @Test
    void cosmicStarLayersBindExistingEquipmentTexturesAndRedNamesStayRegistered() throws IOException {
        // The star layer samples its Sampler0 alpha as the armor mask. The identifier must point at
        // the real equipment texture file, otherwise the missing texture covers the whole mob.
        String horseLayer = read(Path.of("src/main/java/com/superbia/client/SuperbiaHorseArmorLayer.java"));
        assertTrue(horseLayer.contains("\"textures/entity/equipment/horse_body/superbia_horse.png\""));
        assertTrue(Files.exists(ASSETS.resolve("textures/entity/equipment/horse_body/superbia_horse.png")));
        String wolfLayer = read(Path.of("src/main/java/com/superbia/client/SuperbiaWolfArmorLayer.java"));
        assertTrue(wolfLayer.contains("\"textures/entity/equipment/wolf_body/superbia_wolf.png\""));
        assertTrue(Files.exists(ASSETS.resolve("textures/entity/equipment/wolf_body/superbia_wolf.png")));

        // 26.1.2's Item constructor overwrites ITEM_NAME set in Item.Properties; red names are
        // restored by ItemNames through ModifyDefaultComponentsEvent and must list both armors.
        String itemNames = read(Path.of("src/main/java/com/superbia/event/ItemNames.java"));
        assertTrue(itemNames.contains("red(event, ModItems.SUPERBIA_HORSE_ARMOR.get(), \"item.superbia.superbia_horse_armor\");"));
        assertTrue(itemNames.contains("red(event, ModItems.SUPERBIA_WOLF_ARMOR.get(), \"item.superbia.superbia_wolf_armor\");"));

        // The wolf armor material's repairIngredient is still used only as armor-material metadata;
        // items clear REPAIRABLE so no anvil / JEI repair entry is exposed for unbreakable armor.
        String items = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        int clearCount = items.split("component\\(DataComponents\\.REPAIRABLE, \\(Repairable\\) null\\)", -1).length - 1;
        assertTrue(clearCount >= 6, "wolf/horse armors must clear REPAIRABLE like the other unbreakable gear");
    }

    @Test
    void mountStarfieldOpacityIsSoftenedOnlyForTheAnimalArmorLayers() throws IOException {
        String horse = read(Path.of("src/main/java/com/superbia/client/SuperbiaHorseArmorLayer.java"))
                .replaceAll("\\s+", "");
        String wolf = read(Path.of("src/main/java/com/superbia/client/SuperbiaWolfArmorLayer.java"))
                .replaceAll("\\s+", "");
        String expectedMount = "SuperbiaShaderUniforms.set(renderType,SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,"
                + "SuperbiaShaderUniforms.wallTimeSeconds(),SuperbiaShaderUniforms.cameraYaw(),"
                + "SuperbiaShaderUniforms.cameraPitch(),0.35F,0.0F,2.0F,0.0F,null,null);";
        assertTrue(horse.contains(expectedMount), "horse armor starfield opacity must be 0.35F");
        assertTrue(wolf.contains(expectedMount), "wolf armor starfield opacity must be 0.35F");

        // The player armor starfield (cosmicArmor) keeps full 1.0 opacity.
        String player = read(Path.of("src/main/java/com/superbia/client/SuperbiaArmorLayer.java"))
                .replaceAll("\\s+", "");
        assertTrue(player.contains("SuperbiaShaderUniforms.set(renderType,SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,"
                        + "time,yaw,pitch,1.0F,inGui?1.0F:0.0F,2.0F,0.0F,null,null);"),
                "player armor starfield must remain at 1.0 opacity");
        assertFalse(player.contains(",0.35F,"), "player armor must not use the softened mount opacity");
    }

    private static void check(String relative, int width, int height, int nonEmptyPixels,
                              Set<Integer> allowedPalette) throws IOException {
        BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
        assertEquals(width, image.getWidth(), relative);
        assertEquals(height, image.getHeight(), relative);
        int nonEmpty = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) == 0) {
                    continue;
                }
                nonEmpty++;
                int rgb = argb & 0xFFFFFF;
                assertTrue(allowedPalette.contains(rgb),
                        relative + " off-palette color " + Integer.toHexString(rgb));
            }
        }
        assertEquals(nonEmptyPixels, nonEmpty, relative + " alpha silhouette must match its vanilla base");
    }
}
