package com.superbia.item;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM asset/data checks for the Origin Core (pride_origin_core) in the 26.1.2 layout. */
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

    private static String sha256(Path path) throws Exception {
        return HexFormat.of().withUpperCase().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private static String compactSource(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void targetItemDefinitionAndModelUseTheAnimatedIconTexture() throws IOException {
        assertEquals("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"superbia:item/pride_origin_core\"}}",
                compact(ASSETS.resolve("items/pride_origin_core.json")));
        assertEquals("{\"parent\":\"minecraft:item/handheld\",\"textures\":{\"layer0\":\"superbia:item/pride_origin_core\"}}",
                compact(ASSETS.resolve("models/item/pride_origin_core.json")));
        assertTrue(Files.isRegularFile(ASSETS.resolve("textures/item/pride_origin_core.png")));
        assertTrue(Files.isRegularFile(ASSETS.resolve("textures/item/pride_origin_core.png.mcmeta")));
    }

    @Test
    void iconIsAStableColdSteelPearlWhoseGlossFlashesTowardWhite() throws Exception {
        Path png = ASSETS.resolve("textures/item/pride_origin_core.png");
        Path metaFile = ASSETS.resolve("textures/item/pride_origin_core.png.mcmeta");
        assertEquals("974989536F9BBD3984F43046BEB4D82B5129251F81725E2BA854734531050868", sha256(png));
        assertEquals("77FE89253EC5097D3DE5E364321EA87C2EA9CACCF44975253F82F0BE67E996CC", sha256(metaFile));

        String meta = compact(metaFile);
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

        BufferedImage strip = ImageIO.read(png.toFile());
        assertEquals(SIZE, strip.getWidth());
        assertEquals(SIZE * FRAMES, strip.getHeight());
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
    void celestialOverlayMaskIsAWhiteDiscInsideThePearlSilhouette() throws Exception {
        Path maskFile = ASSETS.resolve("textures/mask/pride_origin_core_mask.png");
        assertEquals("AA87DD88031923DB64F73B2ED5D69199C77E5BBE7FB4F4125058A74741A21407", sha256(maskFile));
        BufferedImage icon = ImageIO.read(ASSETS.resolve("textures/item/pride_origin_core.png").toFile());
        BufferedImage mask = ImageIO.read(maskFile.toFile());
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
    void originCoreUsesItsOwnCelestialMenagerieOverlayShader() throws Exception {
        Path vertexFile = ASSETS.resolve("shaders/core/origin_celestial.vsh");
        Path fragmentFile = ASSETS.resolve("shaders/core/origin_celestial.fsh");
        Path metaFile = ASSETS.resolve("shaders/core/origin_celestial.json");
        String vertex = read(vertexFile);
        String fragment = read(fragmentFile);
        String meta = read(metaFile);

        // The 1.21.1 JSON metadata is carried over byte-for-byte; GLSL is adapted to 26.1.2's
        // #version 330 + vanilla UBO imports + SuperbiaParams UBO pipeline.
        assertEquals("7C9FC54514C77C4497725E21D2D9C051CF5F81EEE9523C6D75E3C869A08134A4", sha256(metaFile));
        assertTrue(meta.contains("\"vertex\": \"superbia:origin_celestial\""));
        assertTrue(meta.contains("\"fragment\": \"superbia:origin_celestial\""));
        assertTrue(meta.contains("maskRect") && meta.contains("spriteRect") && meta.contains("time")
                && meta.contains("yaw") && meta.contains("pitch") && meta.contains("guiMode"));
        assertEquals("#version 330", vertex.lines().findFirst().orElse("").trim());
        assertTrue(vertex.contains("#moj_import <minecraft:dynamictransforms.glsl>"));
        assertTrue(vertex.contains("#moj_import <minecraft:projection.glsl>"));
        assertTrue(vertex.contains("ModelViewMat * vec4(Position + ModelOffset, 1.0)"));
        assertTrue(vertex.contains("ProjMat * vp"));
        assertFalse(vertex.lines().anyMatch(line -> line.trim().startsWith("#version 150")));
        assertFalse(vertex.lines().anyMatch(line -> line.trim().startsWith("uniform mat4 ModelViewMat")));

        assertEquals("#version 330", fragment.lines().findFirst().orElse("").trim());
        assertFalse(fragment.lines().anyMatch(line -> line.trim().startsWith("#version 150")));
        assertTrue(fragment.contains("#moj_import <minecraft:dynamictransforms.glsl>"));
        assertTrue(fragment.contains("layout(std140) uniform SuperbiaParams"));
        assertTrue(fragment.contains("vec4 Params0;") && fragment.contains("vec4 Params1;"));
        assertTrue(fragment.contains("vec4 SpriteRect;") && fragment.contains("vec4 MaskRect;"));
        assertTrue(fragment.contains("#define time") && fragment.contains("Params0.x"));
        assertTrue(fragment.contains("#define guiMode") && fragment.contains("Params1.x"));
        assertTrue(fragment.contains("#define spriteRect") && fragment.contains("SpriteRect"));
        assertTrue(fragment.contains("#define maskRect") && fragment.contains("MaskRect"));
        assertFalse(fragment.lines().anyMatch(line -> line.trim().startsWith("uniform float time;")));
        assertFalse(fragment.lines().anyMatch(line -> line.trim().startsWith("uniform float yaw;")));
        assertTrue(fragment.contains("void drawStar("), "new pattern must draw coloured stars");
        assertTrue(fragment.contains("void drawBlackHole("), "new pattern must draw black holes");
        assertTrue(fragment.contains("texture(Sampler0, maskUV).a"), "mask gating principle stays unchanged");
        assertTrue(fragment.contains("radians(yaw)") && fragment.contains("radians(pitch)"),
                "the celestial pattern must react to camera yaw/pitch");
        assertTrue(fragment.contains("rotate2(local - 0.5, spinFar)"),
                "rotate2 must keep (p, angle) argument order for the far layer");
        assertTrue(fragment.contains("rotate2(local - 0.5, spinNear)"),
                "rotate2 must keep (p, angle) argument order for the near layer");
        assertTrue(fragment.contains("ANIM"), "time-based animation must remain present");
    }

    @Test
    void originCoreUsesThe26NativeRenderPipelineAndCelestialOverlayStyle() throws IOException {
        String shaders = read(Path.of("src/main/java/com/superbia/client/SuperbiaShaders.java"));
        assertTrue(shaders.contains("public static RenderPipeline ORIGIN_CELESTIAL;"));
        assertTrue(shaders.contains("effectPipeline(\"origin_celestial\", \"origin_celestial\""));
        assertTrue(shaders.contains("registerIsolated(event, \"origin_celestial\""));
        int isolatedRegistrations = shaders.split("registerIsolated\\(event,", -1).length - 1;
        assertTrue(isolatedRegistrations >= 7,
                "each custom pipeline must be isolated in its own try/catch, found " + isolatedRegistrations);
        assertTrue(shaders.contains("LOGGER.error(\"[superbia] failed to register render pipeline {}\""),
                "pipeline registration failures must be logged without aborting the rest");

        String uniforms = read(Path.of("src/main/java/com/superbia/client/SuperbiaShaderUniforms.java"));
        assertTrue(uniforms.contains("ORIGIN_CELESTIAL"));
        assertTrue(uniforms.contains("pipeline == SuperbiaShaders.ORIGIN_CELESTIAL"));

        String types = read(Path.of("src/main/java/com/superbia/client/SuperbiaRenderTypes.java"));
        assertTrue(types.contains("public static RenderType celestialShell(Identifier mask, float[] spriteRect)"));
        assertTrue(types.contains("RenderSetup.builder(SuperbiaShaders.ORIGIN_CELESTIAL)"));
        assertTrue(types.contains("\"superbia_origin_celestial_\""));
        assertTrue(types.contains("RenderSetup.builder(SuperbiaShaders.COSMIC_SHELL)"),
                "existing cosmic_shell overlay must remain intact");

        String argument = read(Path.of("src/main/java/com/superbia/client/model/CosmicOverlayArgument.java"));
        assertTrue(argument.contains("SuperbiaShaderUniforms.Effect effect"));
        assertTrue(argument.contains("this.effect"));

        String model = read(Path.of("src/main/java/com/superbia/client/model/CosmicOverlayItemModel.java"));
        assertTrue(model.contains("public enum OverlayStyle"));
        assertTrue(model.contains("CELESTIAL"));
        assertTrue(model.contains("OverlayStyle.CELESTIAL"));
        assertTrue(model.contains("SuperbiaRenderTypes.celestialShell"));
        assertTrue(model.contains("Effect.ORIGIN_CELESTIAL"));
        assertTrue(model.contains("OverlayStyle.COSMIC_SHELL"));
        assertTrue(compactSource(Path.of("src/main/java/com/superbia/client/model/CosmicOverlayItemModel.java"))
                        .contains("\"pride_origin_core\"->true"),
                "Origin Core's handheld model transforms must match its minecraft:item/handheld parent");

        String client = compactSource(Path.of("src/main/java/com/superbia/client/SuperbiaClient.java"));
        assertTrue(client.contains("\"pride_origin_core\""));
        assertTrue(client.contains("\"pride_origin_core_mask\""));
        assertTrue(client.contains("OverlayStyle.CELESTIAL"));
        assertFalse(client.contains("Map.entry(\"pride_origin_core\""),
                "Origin Core must not be registered through the ordinary cosmic shell map");
        assertTrue(client.contains("Map.entry(\"superbia_sword\""),
                "ordinary item overlays must remain registered");
        assertTrue(client.contains("Map.entry(\"superbia_wolf_armor\""),
                "existing mount overlays must remain registered");
    }

    @Test
    void originCoreUsesThe26RedNameAndDescriptionHooksAndDefaultContentTags() throws IOException {
        assertTrue(read(Path.of("src/main/java/com/superbia/event/ItemNames.java"))
                .contains("red(event, ModItems.PRIDE_ORIGIN_CORE.get(), \"item.superbia.pride_origin_core\");"),
                "26 red names are applied by ItemNames through ModifyDefaultComponentsEvent");
        String itemsSource = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertTrue(itemsSource.contains("PRIDE_ORIGIN_CORE = ITEMS.registerSimpleItem("));
        assertTrue(itemsSource.contains("\"pride_origin_core\", props -> props.fireResistant().rarity(Rarity.EPIC)"));
        assertTrue(read(Path.of("src/main/java/com/superbia/event/ItemDescriptions.java"))
                .contains("put(map, ModItems.PRIDE_ORIGIN_CORE.get(), \"pride_origin_core\")"));

        String immortal = read(DATA.resolve("tags/item/immortal.json"));
        assertTrue(immortal.contains("\"superbia:pride_origin_core\""));
        String compressor = read(DATA.resolve("tags/item/compressor_blacklist.json"));
        assertTrue(compressor.contains("\"superbia:pride_origin_core\""));
        // immortal is the complete upgrade of harden; the Origin Core is immortal and stays out of harden.
        assertFalse(read(DATA.resolve("tags/item/harden.json")).contains("\"superbia:pride_origin_core\""));

        String zh = read(ASSETS.resolve("lang/zh_cn.json"));
        String en = read(ASSETS.resolve("lang/en_us.json"));
        assertTrue(zh.contains("\"item.superbia.pride_origin_core\": \"本源核心\""));
        assertTrue(zh.contains("\"item.superbia.pride_origin_core.desc\": \"它距离完美只差最后一步。\""));
        assertTrue(en.contains("\"item.superbia.pride_origin_core\": \"Origin Core\""));
        assertTrue(en.contains("\"item.superbia.pride_origin_core.desc\": \"One final step from perfection.\""));
    }

    @Test
    void creativeTabOrdersUnstableVirtualOriginAndIngotInTheFinalSequence() throws IOException {
        String source = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        String display = source.substring(source.indexOf(".displayItems("));
        List<String> accepted = new ArrayList<>();
        Matcher matcher = Pattern.compile("output\\.accept\\(([A-Za-z0-9_.]+)\\.get\\(\\)\\)").matcher(display);
        while (matcher.find()) {
            String name = matcher.group(1);
            int dot = name.lastIndexOf('.');
            accepted.add(dot >= 0 ? name.substring(dot + 1) : name);
        }
        List<String> expected = List.of(
                "GALAXY_IN_JAR",
                "UNSTABLE_SUPERBIA_INGOT",
                "VIRTUAL_UNIVERSE",
                "PRIDE_ORIGIN_CORE",
                "SUPERBIA_INGOT",
                "SUPERBIA_NUGGET",
                "SUPERBIA_BLOCK_ITEM",
                "ADVANCED_UNDYING_TOTEM");
        int start = -1;
        for (int i = 0; i + expected.size() <= accepted.size(); i++) {
            if (accepted.subList(i, i + expected.size()).equals(expected)) {
                start = i;
                break;
            }
        }
        assertTrue(start >= 0, "material region order: " + accepted);
        assertEquals(1, java.util.Collections.frequency(accepted, "PRIDE_ORIGIN_CORE"));
    }
}
