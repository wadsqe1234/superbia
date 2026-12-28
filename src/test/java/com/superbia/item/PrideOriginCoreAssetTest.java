package com.superbia.item;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM asset/data checks for the Origin Core (pride_origin_core). */
class PrideOriginCoreAssetTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ASSETS = RESOURCES.resolve("assets/superbia");
    private static final Path DATA = RESOURCES.resolve("data/superbia");
    private static final int SIZE = 16;
    private static final int FRAMES = 32;
    /** v2 冷钢珍珠色阶（暗部到纯白镜面，共 10 级实际用到）。 */
    private static final Set<Integer> COLD_STEEL_PEARL_PALETTE = Set.of(
            0x172532, 0x24384A, 0x365169, 0x4D6C88, 0x6889A5,
            0x88A9C1, 0xABCDDD, 0xCFE2EE, 0xECF5FA, 0xFFFFFF);
    private static final int PEARL_OPAQUE_PIXELS = 148;

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void modelUsesItsOwnAnimatedIconTexture() throws IOException {
        assertEquals(
                "{\"parent\":\"minecraft:item/handheld\",\"textures\":{\"layer0\":\"superbia:item/pride_origin_core\"}}",
                compact(ASSETS.resolve("models/item/pride_origin_core.json")));
        assertTrue(Files.isRegularFile(ASSETS.resolve("textures/item/pride_origin_core.png")));
    }

    @Test
    void iconIsAStableColdSteelPearlWhoseGlossFlashesTowardWhite() throws IOException {
        BufferedImage strip = ImageIO.read(ASSETS.resolve("textures/item/pride_origin_core.png").toFile());
        assertEquals(SIZE, strip.getWidth());
        assertEquals(SIZE * FRAMES, strip.getHeight());

        String meta = compact(ASSETS.resolve("textures/item/pride_origin_core.png.mcmeta"));
        assertTrue(meta.contains("\"frametime\":2"), "frametime should be 2 ticks");
        assertTrue(meta.contains("\"interpolate\":false"), "animation should not interpolate");
        Matcher indices = Pattern.compile("\"index\":(\\d+)").matcher(meta);
        List<Integer> frameOrder = new ArrayList<>();
        while (indices.find()) {
            frameOrder.add(Integer.parseInt(indices.group(1)));
        }
        assertEquals(FRAMES, frameOrder.size());
        for (int i = 0; i < FRAMES; i++) {
            assertEquals(i, frameOrder.get(i), "frame index at position " + i);
        }

        Set<String> silhouettes = new HashSet<>();
        Set<String> frameAppearances = new HashSet<>();
        Set<Integer> usedColors = new HashSet<>();
        int[] areas = new int[FRAMES];
        double[] meanLuminance = new double[FRAMES];
        int[] brightPixels = new int[FRAMES];
        for (int f = 0; f < FRAMES; f++) {
            StringBuilder silhouette = new StringBuilder(SIZE * SIZE);
            StringBuilder appearance = new StringBuilder(SIZE * SIZE);
            double lumSum = 0.0;
            int bright = 0;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int argb = strip.getRGB(x, f * SIZE + y);
                    boolean opaque = (argb >>> 24) != 0;
                    silhouette.append(opaque ? '1' : '0');
                    appearance.append(String.format("%08X", argb)).append(',');
                    if (opaque) {
                        areas[f]++;
                        int rgb = argb & 0xFFFFFF;
                        usedColors.add(rgb);
                        double lum = 0.299 * ((rgb >> 16) & 0xFF)
                                + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
                        lumSum += lum;
                        if (lum >= 235.0) {
                            bright++;
                        }
                    }
                }
            }
            silhouettes.add(silhouette.toString());
            assertTrue(frameAppearances.add(appearance.toString()), "duplicate colouring at frame " + f);
            meanLuminance[f] = lumSum / Math.max(1, areas[f]);
            brightPixels[f] = bright;
        }
        // v2 设计是一颗圆形冷钢珍珠：外形在 32 帧里保持稳定，不再逐帧变形；
        // 动画来自高光流动与两次“闪烁泛白”脉冲。
        assertEquals(1, silhouettes.size(), "pearl silhouette must stay stable across all frames");
        for (int f = 0; f < FRAMES; f++) {
            assertEquals(PEARL_OPAQUE_PIXELS, areas[f], "pearl area at frame " + f);
        }
        assertEquals(FRAMES, frameAppearances.size(), "every frame should show a distinct sheen state");
        assertEquals(COLD_STEEL_PEARL_PALETTE, usedColors,
                "the pearl must stay on its cold-steel ramp with every tone present");
        double minMean = Arrays.stream(meanLuminance).min().orElse(0.0);
        double maxMean = Arrays.stream(meanLuminance).max().orElse(0.0);
        assertTrue(maxMean - minMean >= 80.0,
                "pearl should flash clearly brighter than its resting gloss, span was " + (maxMean - minMean));
        int peakBright = Arrays.stream(brightPixels).max().orElse(0);
        assertTrue(peakBright >= 50, "flash peaks should whiten most of the pearl face, got " + peakBright + " bright px");
    }

    @Test
    void celestialOverlayMaskIsAWhiteDiscInsideThePearlSilhouette() throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/pride_origin_core.png").toFile());
        BufferedImage mask = ImageIO.read(ASSETS.resolve("textures/mask/pride_origin_core_mask.png").toFile());
        assertEquals(SIZE, mask.getWidth());
        assertEquals(SIZE, mask.getHeight());
        int covered = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int argb = mask.getRGB(x, y);
                if ((argb >>> 24) == 0) {
                    continue;
                }
                assertEquals(0xFFFFFFFF, argb, "mask must be opaque white at " + x + "," + y);
                assertTrue((icon.getRGB(x, y) >>> 24) != 0, "mask must stay inside the pearl silhouette");
                covered++;
            }
        }
        assertTrue(covered >= 90 && covered < PEARL_OPAQUE_PIXELS,
                "overlay mask should cover the inner pearl face but leave the steel rim visible, got " + covered);
    }

    @Test
    void originCoreUsesItsOwnCelestialMenagerieOverlayShader() throws IOException {
        String vertex = read(ASSETS.resolve("shaders/core/origin_celestial.vsh"));
        String fragment = read(ASSETS.resolve("shaders/core/origin_celestial.fsh"));
        String meta = read(ASSETS.resolve("shaders/core/origin_celestial.json"));
        assertTrue(vertex.contains("#version 150"));
        assertTrue(meta.contains("\"vertex\": \"superbia:origin_celestial\""));
        assertTrue(meta.contains("\"fragment\": \"superbia:origin_celestial\""));
        assertTrue(meta.contains("maskRect") && meta.contains("spriteRect") && meta.contains("time")
                && meta.contains("yaw") && meta.contains("pitch") && meta.contains("guiMode"));
        assertTrue(fragment.contains("void drawStar("), "new pattern must draw coloured stars");
        assertTrue(fragment.contains("void drawBlackHole("), "new pattern must draw black holes");
        assertTrue(fragment.contains("texture(Sampler0, maskUV).a"), "mask gating principle stays unchanged");
        assertTrue(fragment.contains("radians(yaw)") && fragment.contains("radians(pitch)"),
                "the celestial pattern must react to camera yaw/pitch");
        assertTrue(fragment.contains("ANIM"), "time-based animation must remain present");
        String client = read(Path.of("src/main/java/com/superbia/client/SuperbiaClient.java"));
        assertTrue(client.contains("\"pride_origin_core\"") && client.contains("mask/pride_origin_core_mask")
                        && client.contains("OverlayStyle.CELESTIAL"),
                "Origin Core must be registered with the celestial overlay style");
    }

    @Test
    void jeiIngredientOrderMatchesCreativeTabCoreOrder() throws IOException {
        Path recipePath = DATA.resolve("recipe/pride_origin_core.json");
        String recipe = compact(recipePath);
        assertTrue(recipe.contains("\"type\":\"superbia:pride_crafting_table_shapeless\""));
        List<String> actual = new ArrayList<>();
        Matcher ingredients = Pattern.compile("\"item\":\"([^\"]+)\"").matcher(recipe);
        while (ingredients.find()) {
            actual.add(ingredients.group(1));
        }
        List<String> expected = List.of(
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
                "superbia:galaxy_in_jar");
        assertEquals(expected, actual, "12 ingredients, one each; nine cores in creative order");
        assertTrue(recipe.contains("\"result\":{\"id\":\"superbia:pride_origin_core\",\"count\":1}"),
                "recipe must yield exactly one Origin Core");

        // The shapeless JEI category places ingredients row-major from the top-left, so the
        // ingredient list order is exactly the preview order. It must follow the creative tab.
        String itemsSource = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        String display = itemsSource.substring(itemsSource.indexOf("displayItems"));
        List<String> creativeCores = new ArrayList<>();
        Matcher coreOrder = Pattern
                .compile("output\\.accept\\(PRIDE_(COPPER|IRON|GOLD|DIAMOND|EMERALD|NETHERITE|COAL|REDSTONE|LAPIS)_CORE\\.get\\(\\)\\)")
                .matcher(display);
        while (coreOrder.find()) {
            creativeCores.add(coreOrder.group(1).toLowerCase(Locale.ROOT));
        }
        List<String> recipeCores = actual.stream()
                .filter(id -> id.startsWith("superbia:pride_") && id.endsWith("_core"))
                .map(id -> id.substring("superbia:pride_".length(), id.length() - "_core".length()))
                .toList();
        assertEquals(List.of("copper", "iron", "gold", "diamond", "emerald", "netherite", "coal", "redstone", "lapis"),
                recipeCores);
        assertEquals(creativeCores, recipeCores, "JEI core order must equal the creative tab core order");
        int lapis = display.indexOf("output.accept(PRIDE_LAPIS_CORE.get());");
        int galaxy = display.indexOf("output.accept(GALAXY_IN_JAR.get());");
        int unstable = display.indexOf("output.accept(UNSTABLE_SUPERBIA_INGOT.get());");
        int origin = display.indexOf("output.accept(PRIDE_ORIGIN_CORE.get());");
        int ingot = display.indexOf("output.accept(SUPERBIA_INGOT.get());");
        assertTrue(lapis >= 0 && galaxy > lapis && unstable > galaxy && origin > unstable
                        && ingot > origin,
                "creative order is nine cores, Galaxy, Unstable Ingot, Origin Core, Superbia Ingot");
    }

    @Test
    void originCoreIsImmortalAndDescribedInBothLanguages() throws IOException {
        assertTrue(read(DATA.resolve("tags/item/immortal.json")).contains("\"superbia:pride_origin_core\""));

        String zh = read(ASSETS.resolve("lang/zh_cn.json"));
        String en = read(ASSETS.resolve("lang/en_us.json"));
        assertTrue(zh.contains("\"item.superbia.pride_origin_core\": \"本源核心\""));
        assertTrue(zh.contains("\"item.superbia.pride_origin_core.desc\": \"它距离完美只差最后一步。\""));
        assertTrue(en.contains("\"item.superbia.pride_origin_core\": \"Origin Core\""));
        assertTrue(en.contains("\"item.superbia.pride_origin_core.desc\": \"One final step from perfection.\""));
        assertFalse(zh.contains("\"item.superbia.pride_origin_core\" :"), "use the plugin's standard key format");
        assertTrue(read(Path.of("src/main/java/com/superbia/event/ItemDescriptions.java"))
                .contains("put(ModItems.PRIDE_ORIGIN_CORE.get(), \"pride_origin_core\")"),
                "the tooltip description must be registered for the new item");
    }
}
