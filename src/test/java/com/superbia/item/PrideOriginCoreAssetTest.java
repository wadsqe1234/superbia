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
    private static final Set<Integer> COLD_STEEL_PALETTE = Set.of(
            0x0C121B, 0x182431, 0x283A4C, 0x3D5669, 0x57778B, 0x81A3B5, 0xBED8E2);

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
    void iconAndAnimationMetadataMatchTheAcceptedAsset() throws Exception {
        Path png = ASSETS.resolve("textures/item/pride_origin_core.png");
        Path metaFile = ASSETS.resolve("textures/item/pride_origin_core.png.mcmeta");
        assertEquals("95890FF61EE1D450EAD609B6974D91A73F14AEB7BA543A09C48D21F8B24E9175", sha256(png));
        assertEquals("77FE89253EC5097D3DE5E364321EA87C2EA9CACCF44975253F82F0BE67E996CC", sha256(metaFile));

        String meta = compact(metaFile);
        assertTrue(meta.contains("\"frametime\":2"));
        assertTrue(meta.contains("\"interpolate\":false"));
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
        Set<Integer> usedColors = new HashSet<>();
        int[] areas = new int[FRAMES];
        for (int f = 0; f < FRAMES; f++) {
            StringBuilder silhouette = new StringBuilder(SIZE * SIZE);
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int argb = strip.getRGB(x, f * SIZE + y);
                    boolean opaque = (argb >>> 24) != 0;
                    silhouette.append(opaque ? '1' : '0');
                    if (opaque) {
                        areas[f]++;
                        usedColors.add(argb & 0xFFFFFF);
                    }
                }
            }
            assertTrue(silhouettes.add(silhouette.toString()), "duplicate silhouette at frame " + f);
        }
        assertEquals(FRAMES, silhouettes.size());
        for (int f = 0; f < FRAMES; f++) {
            assertTrue(areas[f] >= 60 && areas[f] <= 180, "frame " + f + " area " + areas[f]);
        }
        assertEquals(COLD_STEEL_PALETTE, usedColors);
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
