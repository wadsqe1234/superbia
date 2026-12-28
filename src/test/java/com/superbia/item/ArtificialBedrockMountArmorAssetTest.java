package com.superbia.item;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM contract checks for the two Artificial Bedrock animal armor items' static data. */
class ArtificialBedrockMountArmorAssetTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/superbia");
    private static final Path RECIPES = Path.of("src/main/resources/data/superbia/recipe");
    private static final Set<Integer> BEDROCK_RAMP = Set.of(
            0x1C1C1E, 0x2E2E30, 0x424244, 0x58585A, 0x6E6E70, 0x868688, 0xA2A2A4, 0xC4C4C6);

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
    void iconsAndEntityTexturesKeepVanillaSilhouetteAndUseOnlyBedrockGreyPalette() throws IOException {
        checkTexture("textures/item/artificial_bedrock_horse_armor.png", 16, 16, 89);
        checkTexture("textures/item/artificial_bedrock_wolf_armor.png", 16, 16, 74);
        checkTexture("textures/entity/equipment/horse_body/artificial_bedrock_horse.png", 64, 64, 1197);
        checkTexture("textures/entity/equipment/wolf_body/artificial_bedrock_wolf.png", 64, 32, 368);
    }

    @Test
    void horseIconSaddleUsesDarkerBedrockStepsThanTheArmorPlates() throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/artificial_bedrock_horse_armor.png").toFile());
        // Vanilla diamond_horse_armor has its gold saddle at x=5..8, y=8..12. In the recolour that
        // block must stay on the three darkest palette steps (red channel 28/46/66) so it does not
        // blend into the lighter turquoise-derived plates around it.
        for (int y = 8; y <= 12; y++) {
            for (int x = 5; x <= 8; x++) {
                int red = (icon.getRGB(x, y) >>> 16) & 0xFF;
                assertTrue(red <= 66, "saddle pixel " + x + "," + y + " should be a dark Bedrock step");
            }
        }
        // Neighbouring plate pixel on the right stays clearly lighter than the saddle's brightest step.
        int plateRed = (icon.getRGB(10, 8) >>> 16) & 0xFF;
        assertTrue(plateRed > 66, "adjacent armor plate should contrast with the saddle");
    }

    private static void checkTexture(String relative, int width, int height, int opaquePixels) throws IOException {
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
                assertTrue(BEDROCK_RAMP.contains(argb & 0xFFFFFF),
                        relative + " has non-palette pixel at " + x + "," + y);
            }
        }
        assertEquals(opaquePixels, opaque, relative + " alpha silhouette must match the vanilla source");
    }
}
