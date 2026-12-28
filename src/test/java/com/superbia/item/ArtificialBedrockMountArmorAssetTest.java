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

/** Pure-JVM contract checks for the two Artificial Bedrock animal armor items' static data. */
class ArtificialBedrockMountArmorAssetTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/superbia");
    private static final Path RECIPES = Path.of("src/main/resources/data/superbia/recipe");
    private static final Set<Integer> BEDROCK_RAMP = Set.of(
            0x1C1C1E, 0x2E2E30, 0x424244, 0x58585A, 0x6E6E70, 0x868688, 0xA2A2A4, 0xC4C4C6);
    /**
     * Warm oxblood leather used for the horse saddle and the wolf armor's undercoat / straps / claw pads.
     * Added in the v2 icon pass so the stone plates no longer read as one flat grey block.
     */
    private static final Set<Integer> LEATHER_ACCENTS = Set.of(
            0xA94A30, 0x7F3525, 0x5D241A, 0x3F1610, 0x250B07);
    private static final Set<Integer> ICON_PALETTE = union(BEDROCK_RAMP, LEATHER_ACCENTS);

    private static Set<Integer> union(Set<Integer> a, Set<Integer> b) {
        Set<Integer> out = new HashSet<>(a);
        out.addAll(b);
        return Set.copyOf(out);
    }

    private static double lum(int rgb) {
        return 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
    }

    private static String compact(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8).replaceAll("\\s+", "");
    }

    @Test
    void smithingRecipesUseTheArtificialBedrockTemplateAndCorrectBase() throws IOException {
        String template = "\"template\":\"superbia:artificial_bedrock_smithing_template\"";
        String addition = "\"addition\":\"superbia:artificial_bedrock\"";

        String horse = compact(RECIPES.resolve("artificial_bedrock_horse_armor_smithing.json"));
        assertTrue(horse.contains("\"type\":\"minecraft:smithing_transform\""));
        assertTrue(horse.contains(template));
        assertTrue(horse.contains("\"base\":\"minecraft:diamond_horse_armor\""));
        assertTrue(horse.contains(addition));
        assertTrue(horse.contains("\"result\":{\"id\":\"superbia:artificial_bedrock_horse_armor\",\"count\":1}"));

        String wolf = compact(RECIPES.resolve("artificial_bedrock_wolf_armor_smithing.json"));
        assertTrue(wolf.contains("\"type\":\"minecraft:smithing_transform\""));
        assertTrue(wolf.contains(template));
        assertTrue(wolf.contains("\"base\":\"minecraft:wolf_armor\""));
        assertTrue(wolf.contains(addition));
        assertTrue(wolf.contains("\"result\":{\"id\":\"superbia:artificial_bedrock_wolf_armor\",\"count\":1}"));
    }

    @Test
    void itemModelsPointAtTheDedicatedGeneratedTextures() throws IOException {
        for (String id : new String[]{"artificial_bedrock_horse_armor", "artificial_bedrock_wolf_armor"}) {
            String model = compact(ASSETS.resolve("models/item/" + id + ".json"));
            assertEquals("{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"superbia:item/" + id + "\"}}",
                    model);
            String definition = compact(ASSETS.resolve("items/" + id + ".json"));
            assertEquals("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/" + id + "\"}}",
                    definition);
        }
    }

    @Test
    void equipmentAssetsUseTheDedicatedArmorLayerTextures() throws IOException {
        assertEquals("{\"layers\":{\"horse_body\":[{\"texture\":\"superbia:artificial_bedrock_horse\"}]}}",
                compact(ASSETS.resolve("equipment/artificial_bedrock_horse.json")));
        assertEquals("{\"layers\":{\"wolf_body\":[{\"texture\":\"superbia:artificial_bedrock_wolf\"}]}}",
                compact(ASSETS.resolve("equipment/artificial_bedrock_wolf.json")));
    }

    @Test
    void iconsKeepVanillaSilhouetteAndMixBedrockStoneWithOxbloodLeatherAccents() throws IOException {
        // v2 art: armor plates stay on the 8-step Artificial Bedrock grey ramp; saddle / undercoat / straps
        // are warm dark leather accents. No metal-style highlights or foreign colours are allowed.
        checkTexture("textures/item/artificial_bedrock_horse_armor.png", 16, 16, 89, ICON_PALETTE);
        checkTexture("textures/item/artificial_bedrock_wolf_armor.png", 16, 16, 74, ICON_PALETTE);
    }

    @Test
    void entityTexturesKeepVanillaSilhouetteAndMixBedrockStoneWithLeatherHarness() throws IOException {
        // Worn mount textures follow the v2 icon direction as well: mottled bedrock-grey plates with
        // warm oxblood leather saddle / harness / straps. No metal highlights or foreign colours.
        checkTexture("textures/entity/equipment/horse_body/artificial_bedrock_horse.png",
                64, 64, 1197, ICON_PALETTE);
        checkTexture("textures/entity/equipment/wolf_body/artificial_bedrock_wolf.png",
                64, 32, 368, ICON_PALETTE);
    }

    @Test
    void entityBedrockPlatesUseMottledStoneStepsAndLeatherAccents() throws IOException {
        for (String[] spec : new String[][]{
                {"textures/entity/equipment/horse_body/artificial_bedrock_horse.png", "100"},
                {"textures/entity/equipment/wolf_body/artificial_bedrock_wolf.png", "30"}}) {
            String relative = spec[0];
            int minLeather = Integer.parseInt(spec[1]);
            BufferedImage texture = ImageIO.read(ASSETS.resolve(relative).toFile());
            Set<Integer> stoneSteps = new HashSet<>();
            int leather = 0;
            for (int y = 0; y < texture.getHeight(); y++) {
                for (int x = 0; x < texture.getWidth(); x++) {
                    int argb = texture.getRGB(x, y);
                    if ((argb >>> 24) == 0) {
                        continue;
                    }
                    int rgb = argb & 0xFFFFFF;
                    if (BEDROCK_RAMP.contains(rgb)) {
                        stoneSteps.add(rgb);
                    } else if (LEATHER_ACCENTS.contains(rgb)) {
                        leather++;
                    }
                }
            }
            assertTrue(stoneSteps.size() >= 6,
                    relative + " should use at least 6 bedrock stone steps, found " + stoneSteps.size());
            assertTrue(leather >= minLeather,
                    relative + " should keep visible leather accents, found " + leather + " px");
        }
    }

    @Test
    void bedrockArmorPlatesUseSeveralStoneStepsSoTheyReadAsMottledBedrock() throws IOException {
        for (String relative : new String[]{
                "textures/item/artificial_bedrock_horse_armor.png",
                "textures/item/artificial_bedrock_wolf_armor.png"}) {
            BufferedImage icon = ImageIO.read(ASSETS.resolve(relative).toFile());
            Set<Integer> stoneSteps = new HashSet<>();
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = icon.getRGB(x, y);
                    if ((argb >>> 24) != 0 && BEDROCK_RAMP.contains(argb & 0xFFFFFF)) {
                        stoneSteps.add(argb & 0xFFFFFF);
                    }
                }
            }
            assertTrue(stoneSteps.size() >= 6,
                    relative + " should mix at least 6 bedrock stone steps, found " + stoneSteps.size());
        }
    }

    @Test
    void horseIconSaddleIsOxbloodLeatherContrastingWithLighterBedrockPlates() throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/artificial_bedrock_horse_armor.png").toFile());
        // Saddle block of the vanilla horse-armor icon: x=5..8, y=8..12.
        double saddleMaxLum = 0.0;
        for (int y = 8; y <= 12; y++) {
            for (int x = 5; x <= 8; x++) {
                int rgb = icon.getRGB(x, y) & 0xFFFFFF;
                assertTrue(LEATHER_ACCENTS.contains(rgb),
                        "saddle pixel " + x + "," + y + " should be oxblood leather");
                int red = (rgb >> 16) & 0xFF;
                int green = (rgb >> 8) & 0xFF;
                int blue = rgb & 0xFF;
                assertTrue(red > green + 18 && red > blue + 22,
                        "saddle pixel " + x + "," + y + " should read as warm leather, not cool stone");
                saddleMaxLum = Math.max(saddleMaxLum, lum(rgb));
            }
        }
        // The shoulder highlight beside the saddle must stay on the bedrock ramp and out-shine the leather.
        int plate = icon.getRGB(9, 8) & 0xFFFFFF;
        assertTrue(BEDROCK_RAMP.contains(plate), "adjacent armor plate should stay on the bedrock ramp");
        assertFalse(LEATHER_ACCENTS.contains(plate), "armor plate must not borrow the saddle's leather tones");
        assertTrue(lum(plate) - saddleMaxLum >= 50.0,
                "plate highlight should stand well above the leather saddle in luminance");
    }

    private static void checkTexture(String relative, int width, int height, int opaquePixels,
                                     Set<Integer> allowedPalette) throws IOException {
        BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
        assertEquals(width, image.getWidth(), relative + " width");
        assertEquals(height, image.getHeight(), relative + " height");
        int opaque = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = image.getRGB(x, y);
                int alpha = argb >>> 24;
                if (alpha == 0) {
                    continue;
                }
                opaque++;
                assertTrue(allowedPalette.contains(argb & 0xFFFFFF),
                        relative + " has non-palette pixel at " + x + "," + y);
            }
        }
        assertEquals(opaquePixels, opaque, relative + " alpha silhouette must match the vanilla source");
    }
}
