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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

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
    /** Superbia ingot blues used for the reworked harness cloth alongside the armor-series cold steel. */
    private static final Set<Integer> INGOT_BLUES = Set.of(0x6876A8, 0x3A446A);
    private static final Set<Integer> HARNESS_PALETTE = union(ARMOR_SERIES_PALETTE, INGOT_BLUES);
    /** The former gold accent ramp must no longer appear on any of the three reworked Superbia textures. */
    private static final Set<Integer> GOLD_ACCENTS = Set.of(
            0xFFE066, 0xE9B53E, 0xBC842B, 0x86561C, 0x523211, 0x2E1B09);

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
        assertTrue(items.contains("superbiaToolProps(props,\"superbia_spear\").spear(ToolMaterial.NETHERITE,1.15F,2.0F,0.25F,2.5F,9.0F,5.5F,5.1F,8.75F,4.6F).component(DataComponents.REPAIRABLE,(Repairable)null).component(DataComponents.ENCHANTABLE,null)"));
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

        // v2 art direction (approved): blue + cold steel only.
        //   nautilus armor (icon + worn): exactly the Superbia armor-series palette;
        //   harness (icon + worn): armor-series cold steel + Superbia ingot blues for the cloth panels.
        //   (The spear is an animated 12-frame strip reusing the superbia_sword blade palette;
        //    its palette/animation is verified separately in spearIsAnimatedWithTheSwordBladePaletteAndWhitePulse.)
        TextureSpec[] specs = {
                new TextureSpec("textures/item/superbia_nautilus_armor.png", 16, 16, 152, ARMOR_SERIES_PALETTE, 6),
                new TextureSpec("textures/entity/equipment/nautilus_body/superbia_nautilus.png", 128, 128, 1588,
                        ARMOR_SERIES_PALETTE, 8),
                new TextureSpec("textures/item/superbia_harness.png", 16, 16, 163, HARNESS_PALETTE, 8),
                new TextureSpec("textures/entity/equipment/happy_ghast_body/superbia_harness.png", 128, 128, 3515,
                        HARNESS_PALETTE, 10)
        };
        for (TextureSpec spec : specs) {
            String relative = spec.path;
            BufferedImage image = ImageIO.read(ASSETS.resolve(relative).toFile());
            assertEquals(spec.width, image.getWidth(), relative + " width");
            assertEquals(spec.height, image.getHeight(), relative + " height");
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
                    assertTrue(spec.allowed.contains(rgb),
                            relative + " has off-palette pixel " + Integer.toHexString(rgb) + " at " + x + "," + y);
                    assertFalse(GOLD_ACCENTS.contains(rgb),
                            relative + " must no longer use gold " + Integer.toHexString(rgb) + " at " + x + "," + y);
                    used.add(rgb);
                }
            }
            assertEquals(spec.opaque, opaque, relative + " alpha silhouette must match its vanilla base");
            assertTrue(used.size() >= spec.minColors,
                    relative + " should mix the blue/cold-steel palette, got " + used.size());
            assertTrue(Collections.disjoint(used, GOLD_ACCENTS), relative + " still contains gold accents");
        }
    }

    private record TextureSpec(String path, int width, int height, int opaque,
                               Set<Integer> allowed, int minColors) {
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
        // v9 spearhead masks cover ONLY the blade + inlaid star gem (same 48 px region as v2): the purple/steel
        // collar, shaft, cyan rings and purple pommel are all on the shaft side and stay OUTSIDE the overlay.
        // GUI: 48 px = rows 0..6 (43) + row 7 x=10..12 (3) + row 8 x=11..12 (2).
        // in-hand: 48 px = rows 0..6 (43) + row 7 x=3..5 (3) + row 8 x=3..4 (2).
        checkPartialMask("textures/item/superbia_spear.png", "textures/mask/superbia_spear_head_mask.png",
                16, 16, 48,
                (x, y) -> y <= 6 || (y == 7 && x >= 10) || (y == 8 && x >= 11));
        checkPartialMask("textures/item/superbia_spear_in_hand.png",
                "textures/mask/superbia_spear_in_hand_head_mask.png", 32, 32, 48,
                (x, y) -> y <= 6 || (y == 7 && x >= 3 && x <= 5) || (y == 8 && x >= 3 && x <= 4));
        checkHarnessGogglesMask();
    }

    private static void checkPartialMask(String iconRel, String maskRel, int width, int height, int expectedCovered,
                                         BiPredicate<Integer, Integer> isHead) throws IOException {
        BufferedImage icon = ImageIO.read(ASSETS.resolve(iconRel).toFile());
        BufferedImage mask = ImageIO.read(ASSETS.resolve(maskRel).toFile());
        assertEquals(width, mask.getWidth());
        assertEquals(height, mask.getHeight());
        int covered = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean iconOpaque = (icon.getRGB(x, y) >>> 24) != 0;
                boolean shouldCover = iconOpaque && isHead.test(x, y);
                int maskPixel = mask.getRGB(x, y);
                if (shouldCover) {
                    assertEquals(0xFFFFFFFF, maskPixel, maskRel + " must cover spearhead pixel " + x + "," + y);
                    covered++;
                } else {
                    assertEquals(0, maskPixel >>> 24, maskRel + " must not cover shaft/background pixel " + x + "," + y);
                }
            }
        }
        assertEquals(expectedCovered, covered, maskRel + " spearhead coverage");
    }

    private static void checkHarnessGogglesMask() throws IOException {
        BufferedImage harness = ImageIO.read(
                ASSETS.resolve("textures/entity/equipment/happy_ghast_body/superbia_harness.png").toFile());
        BufferedImage mask = ImageIO.read(
                ASSETS.resolve("textures/entity/equipment/happy_ghast_body/superbia_harness_goggles_mask.png").toFile());
        assertEquals(128, mask.getWidth());
        assertEquals(128, mask.getHeight());
        int covered = 0;
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                int maskPixel = mask.getRGB(x, y);
                if ((maskPixel >>> 24) == 0) {
                    continue;
                }
                covered++;
                assertEquals(0xFFFFFFFF, maskPixel, "goggle mask must be opaque white at " + x + "," + y);
                assertTrue((harness.getRGB(x, y) >>> 24) != 0, "goggle mask must stay inside the harness silhouette");
                // Only the separate goggle UV island (bbox x 4..47, y 74..83) may light up the starfield layer.
                assertTrue(x >= 4 && x <= 47 && y >= 74 && y <= 83,
                        "goggle mask has a pixel outside the goggle UV island at " + x + "," + y);
            }
        }
        assertEquals(316, covered, "the starfield overlay mask must cover exactly the goggle UV island");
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
        assertTrue(harnessLayer.contains("\"textures/entity/equipment/happy_ghast_body/superbia_harness_goggles_mask.png\""));
        assertTrue(harnessLayer.contains("ModelLayers.HAPPY_GHAST_HARNESS"));
        assertTrue(harnessLayer.contains("ModelLayers.HAPPY_GHAST_BABY_HARNESS"));
        assertTrue(harnessLayer.contains("ModItems.SUPERBIA_HARNESS.get()"));
        assertTrue(harnessLayer.contains("SuperbiaRenderTypes.cosmicArmor(GOGGLES_MASK)"),
                "harness starfield must sample the goggle-only overlay mask");
        assertFalse(harnessLayer.contains("cosmicArmor(TEXTURE)"),
                "harness starfield must no longer cover the whole harness texture (FPS cost on Happy Ghast)");
        assertTrue(harnessLayer.contains("SuperbiaShaderUniforms.cameraPitch(),0.35F,0.0F,2.0F,0.0F,null,null"));

        // All four Superbia animal-armor starfield layers must keep the exact same softened parameters
        // (opacity 0.35, useMask=2 alpha mask) so the starfield depth stays unified.
        for (String layerFile : new String[]{"SuperbiaHorseArmorLayer.java", "SuperbiaWolfArmorLayer.java",
                "SuperbiaNautilusArmorLayer.java", "SuperbiaHarnessLayer.java"}) {
            String layerSource = compact(Path.of("src/main/java/com/superbia/client/" + layerFile));
            assertTrue(layerSource.contains("SuperbiaShaderUniforms.cameraPitch(),0.35F,0.0F,2.0F,0.0F,null,null"),
                    layerFile + " must use the unified animal-armor starfield depth (0.35F, useMask 2.0F)");
        }
    }

    @Test
    void spearIsAnimatedWithTheSwordBladePaletteAndWhitePulse() throws IOException {
        // Source reference: superbia_sword.png 12-frame blade palette (rows 0..10 of each 16px frame).
        BufferedImage sword = ImageIO.read(ASSETS.resolve("textures/item/superbia_sword.png").toFile());
        assertEquals(16, sword.getWidth());
        assertEquals(192, sword.getHeight());
        Set<Integer> swordBladeColors = new HashSet<>();
        for (int frame = 0; frame < 12; frame++) {
            for (int y = 0; y < 11; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = sword.getRGB(x, frame * 16 + y);
                    if ((argb >>> 24) != 0) {
                        swordBladeColors.add(argb & 0xFFFFFF);
                    }
                }
            }
        }
        assertEquals(65, swordBladeColors.size(), "superbia_sword blade palette across 12 frames");

        Set<Integer> v9GemAccents = Set.of(0x96F5FF, 0x60E2FF);
        Set<Integer> v9SteelPurples = Set.of(0x5F5381, 0x524381);
        Set<Integer> allowed = union(union(ARMOR_SERIES_PALETTE, swordBladeColors), v9SteelPurples);
        //        path,                                   width, frameOpaque, mask
        String[][] specs = {
                {"textures/item/superbia_spear.png", "16", "74", "textures/mask/superbia_spear_head_mask.png"},
                {"textures/item/superbia_spear_in_hand.png", "32", "122",
                        "textures/mask/superbia_spear_in_hand_head_mask.png"}
        };
        for (String[] spec : specs) {
            String relative = spec[0];
            int w = Integer.parseInt(spec[1]);
            int frameOpaque = Integer.parseInt(spec[2]);
            BufferedImage strip = ImageIO.read(ASSETS.resolve(relative).toFile());
            BufferedImage mask = ImageIO.read(ASSETS.resolve(spec[3]).toFile());
            assertEquals(w, strip.getWidth(), relative + " frame width");
            assertEquals(w * 12, strip.getHeight(), relative + " must be a 12-frame vertical animation strip");
            String meta = compact(ASSETS.resolve(relative + ".mcmeta"));
            assertTrue(meta.contains("\"frametime\":3"), relative + " must use the sword's frametime 3");
            assertTrue(meta.contains("\"interpolate\":false"), relative + " must use the sword's non-interpolated frames");
            assertEquals(12, meta.split("\"index\":", -1).length - 1, relative + " must list 12 frames");

            // v9: the white pulse lives on the blade pixels only (sword-blade palette roles); the star gem inlay,
            // purple/steel collar, cyan shaft rings and purple pommel stay static.
            boolean[] pulsing = new boolean[w * w];
            int pulsingCount = 0;
            for (int y = 0; y < w; y++) {
                for (int x = 0; x < w; x++) {
                    int rest = strip.getRGB(x, y);
                    int peak = strip.getRGB(x, 6 * w + y);
                    if ((rest >>> 24) != 0 && (rest & 0xFFFFFF) != (peak & 0xFFFFFF)) {
                        pulsing[y * w + x] = true;
                        pulsingCount++;
                        assertTrue((mask.getRGB(x, y) >>> 24) != 0,
                                relative + " white pulse must stay inside the spearhead mask at " + x + "," + y);
                    }
                }
            }
            assertEquals(43, pulsingCount, relative + " pulsing (blade) pixel count");

            Set<Integer> headColors = new HashSet<>();
            Set<Integer> outsideColors = new HashSet<>();
            double[] headMeanLum = new double[12];
            double[] bladeMeanLum = new double[12];
            for (int frame = 0; frame < 12; frame++) {
                int opaque = 0;
                int headCount = 0;
                int bladeCount = 0;
                double headLumSum = 0.0;
                double bladeLumSum = 0.0;
                for (int y = 0; y < w; y++) {
                    for (int x = 0; x < w; x++) {
                        int argb = strip.getRGB(x, frame * w + y);
                        if ((argb >>> 24) == 0) {
                            continue;
                        }
                        opaque++;
                        int rgb = argb & 0xFFFFFF;
                        assertTrue(allowed.contains(rgb), relative + " frame " + frame
                                + " off-palette pixel " + Integer.toHexString(rgb) + " at " + x + "," + y);
                        assertFalse(GOLD_ACCENTS.contains(rgb),
                                relative + " must not use gold " + Integer.toHexString(rgb));
                        boolean head = (mask.getRGB(x, y) >>> 24) != 0;
                        double lum = 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
                        if (head) {
                            headCount++;
                            // v9 spearhead = sword-blade palette pixels + the 5 px ice-cyan star gem inlay.
                            assertTrue(swordBladeColors.contains(rgb) || v9GemAccents.contains(rgb),
                                    relative + " frame " + frame + " spearhead pixel must be sword-blade palette or an ice-cyan star-gem accent: "
                                            + Integer.toHexString(rgb) + " at " + x + "," + y);
                            headColors.add(rgb);
                            headLumSum += lum;
                            if (pulsing[y * w + x]) {
                                bladeCount++;
                                assertTrue(swordBladeColors.contains(rgb),
                                        relative + " frame " + frame + " pulsing blade pixel must come from the sword blade palette");
                                bladeLumSum += lum;
                            }
                        } else {
                            assertFalse(pulsing[y * w + x], relative + " white pulse must stay on the spearhead");
                            // v9 shaft side: v2 dark cold steel + purple collar/pommel (#5F5381/#524381) + bright steel S (#ACB8D0) + cyan rings (#60E2FF).
                            assertTrue(ARMOR_SERIES_PALETTE.contains(rgb) || v9SteelPurples.contains(rgb) || rgb == 0xACB8D0,
                                    relative + " shaft must stay on the cold-steel armor-series palette, the v9 purple collar/pommel or the bright steel collar edge: " + Integer.toHexString(rgb));
                            assertTrue(lum <= 130.0 || rgb == 0xACB8D0 || rgb == 0x60E2FF,
                                    relative + " shaft pixel too bright at " + x + "," + y + " lum=" + lum);
                            outsideColors.add(rgb);
                        }
                    }
                }
                assertEquals(frameOpaque, opaque, relative + " frame " + frame + " silhouette");
                assertEquals(48, headCount, relative + " frame " + frame + " spearhead pixel count");
                assertEquals(43, bladeCount, relative + " frame " + frame + " pulsing blade pixel count");
                headMeanLum[frame] = headLumSum / headCount;
                bladeMeanLum[frame] = bladeLumSum / bladeCount;
            }
            assertTrue(headColors.size() >= 35,
                    relative + " spearhead should use the rich sword blade palette + star gem, got " + headColors.size() + " colours");
            assertTrue(headColors.contains(0x96F5FF) && headColors.contains(0x60E2FF),
                    relative + " v9 spearhead must carry the ice-cyan star gem inlay (#96F5FF / #60E2FF)");
            // the purple collar/pommel and the cyan rings must live on the shaft side, outside the overlay mask
            assertTrue(outsideColors.contains(0x5F5381) && outsideColors.contains(0x524381),
                    relative + " v9 purple collar/pommel must sit outside the head mask (they belong to the shaft)");
            assertTrue(outsideColors.contains(0x60E2FF),
                    relative + " v9 cyan shaft ring must sit outside the head mask");
            // white pulse on the blade pixels (sword-blade palette roles):
            assertTrue(bladeMeanLum[6] - bladeMeanLum[0] >= 20.0,
                    relative + " blade must show the sword-style white pulse: frame0=" + bladeMeanLum[0] + " frame6=" + bladeMeanLum[6]);
            assertTrue(headMeanLum[6] - headMeanLum[0] >= 20.0,
                    relative + " spearhead overall should brighten toward the frame-6 peak: frame0=" + headMeanLum[0] + " frame6=" + headMeanLum[6]);
            // symmetric breathing cycle like the sword (peak at frame 6, then back down)
            assertTrue(bladeMeanLum[3] > bladeMeanLum[0] && bladeMeanLum[9] > bladeMeanLum[0],
                    relative + " brightness should rise toward and fall from the frame-6 peak");
        }
    }

    @Test
    void tagsGuideLangAndRecipesIncludeTheNewItems() throws IOException {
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
        assertTrue(toolRecipes.contains("superbia:superbia_spear"), "superbia_spear recipe must be listed in the guide");
        assertTrue(gearItems.contains("superbia:superbia_nautilus_armor"));
        assertTrue(gearItems.contains("superbia:superbia_harness"));
        assertTrue(gearRecipes.contains("superbia:superbia_nautilus_armor"),
                "superbia_nautilus_armor recipe must be listed in the guide");
        assertTrue(gearRecipes.contains("superbia:superbia_harness"),
                "superbia_harness recipe must be listed in the guide");

        for (String lang : new String[]{"zh_cn.json", "en_us.json"}) {
            JsonObject text = json(ASSETS.resolve("lang/" + lang));
            assertEquals(461, text.size(), lang + " key count");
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
        assertTrue(zh.contains("维度裂隙之矛：戳刺和冲锋皆拥有极高的杀伤力，可以直接斩杀大多数生物。"),
                "the spear guide line must be exactly the new replacement sentence");
        assertTrue(en.contains("Dimensional Rift Spear: both its stab and charge have devastating killing power and can directly slay most creatures."),
                "the spear guide line must be exactly the new replacement sentence");
        assertFalse(zh.contains("拥有惊人的攻速与无限耐久") || zh.contains("矛头浮现星空")
                        || zh.contains("右键冲锋暂时与下界合金矛相同"),
                "all old Dimensional Rift Spear guide wording must be gone from zh");
        assertFalse(en.contains("remarkable attack speed and infinite durability")
                        || en.contains("with a starfield over its spearhead")
                        || en.contains("its right-click charge currently matches the netherite spear"),
                "all old Dimensional Rift Spear guide wording must be gone from en");
        assertTrue(zh.contains("渊海挽歌鹦鹉螺铠与畅游银河挽具"));
        assertTrue(en.contains("Abyssal Elegy Nautilus Armor and Galaxy Roamer Harness"));
        assertFalse(json(ASSETS.resolve("lang/zh_cn.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("人造基岩矛"),
                "Artificial Bedrock Spear guide line must be removed");
        assertFalse(json(ASSETS.resolve("lang/en_us.json")).get("guide.superbia.artificial_bedrock_gear.text")
                        .getAsString().contains("Artificial Bedrock Spear"),
                "Artificial Bedrock Spear guide line must be removed");

    }

    @Test
    void newSuperbiaGearRecipesMatchTheAuthorProvidedPrideTableGrids() throws IOException {
        // Dimensional Rift Spear — 9x9 Pride Crafting Table grid.
        JsonObject spear = json(DATA.resolve("recipe/superbia_spear.json"));
        assertEquals("superbia:pride_crafting_table", spear.get("type").getAsString());
        List<String> spearRows = strings(spear.getAsJsonArray("pattern"));
        assertEquals(List.of(
                "    SSSSS",
                "    SUUCS",
                "     SUUS",
                "     BSUS",
                "    B  SS",
                "   B     ",
                "  B      ",
                " B       ",
                "B        "), spearRows);
        assertTrue(spearRows.stream().allMatch(row -> row.length() == 9));
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock",
                "S", "superbia:superbia_ingot",
                "U", "superbia:unstable_superbia_ingot",
                "C", "superbia:pride_origin_core"), keyMap(spear));
        assertEquals(Map.of('S', 13, 'U', 5, 'C', 1, 'B', 6), counts(spearRows));
        assertResult(spear, "superbia:superbia_spear");

        // Abyssal Elegy Nautilus Armor — 3x4 grid.
        JsonObject nautilus = json(DATA.resolve("recipe/superbia_nautilus_armor.json"));
        assertEquals("superbia:pride_crafting_table", nautilus.get("type").getAsString());
        List<String> nautilusRows = strings(nautilus.getAsJsonArray("pattern"));
        assertEquals(List.of(" GGS", " SBS", "SSS "), nautilusRows);
        assertTrue(nautilusRows.stream().allMatch(row -> row.length() == 4));
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock_nautilus_armor",
                "S", "superbia:superbia_ingot",
                "G", "superbia:galaxy_in_jar"), keyMap(nautilus));
        assertEquals(Map.of('G', 2, 'S', 6, 'B', 1), counts(nautilusRows));
        assertResult(nautilus, "superbia:superbia_nautilus_armor");

        // Galaxy Roamer Harness — 3x5 grid.
        JsonObject harness = json(DATA.resolve("recipe/superbia_harness.json"));
        assertEquals("superbia:pride_crafting_table", harness.get("type").getAsString());
        List<String> harnessRows = strings(harness.getAsJsonArray("pattern"));
        assertEquals(List.of(" SSS ", "SGBGS", "  S  "), harnessRows);
        assertTrue(harnessRows.stream().allMatch(row -> row.length() == 5));
        assertEquals(Map.of(
                "B", "superbia:artificial_bedrock_harness",
                "S", "superbia:superbia_ingot",
                "G", "superbia:galaxy_in_jar"), keyMap(harness));
        assertEquals(Map.of('S', 6, 'G', 2, 'B', 1), counts(harnessRows));
        assertResult(harness, "superbia:superbia_harness");

        // Only these three recipes may produce the three 26.1.2-exclusive Superbia items.
        for (String id : new String[]{"superbia_spear", "superbia_nautilus_armor", "superbia_harness"}) {
            int produced = 0;
            try (var stream = Files.list(DATA.resolve("recipe"))) {
                for (Path recipe : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                    if (compact(recipe).contains("\"result\":{\"id\":\"superbia:" + id + "\"")) {
                        produced++;
                    }
                }
            }
            assertEquals(1, produced, "exactly one recipe may produce " + id);
        }
    }

    private static Map<String, String> keyMap(JsonObject recipe) {
        Map<String, String> keys = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : recipe.getAsJsonObject("key").entrySet()) {
            keys.put(entry.getKey(), entry.getValue().getAsString());
        }
        return keys;
    }

    private static Map<Character, Integer> counts(List<String> rows) {
        Map<Character, Integer> result = new HashMap<>();
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                if (c != ' ') {
                    result.merge(c, 1, Integer::sum);
                }
            }
        }
        return result;
    }

    private static void assertResult(JsonObject recipe, String itemId) {
        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals(itemId, result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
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

    @Test
    void creativeTabOrdersArtificialBedrockSpearAfterSwordAndBowAfterSpear() throws IOException {
        String items = compact(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertTrue(items.contains("output.accept(ARTIFICIAL_BEDROCK_SWORD.get());"
                        + "output.accept(ARTIFICIAL_BEDROCK_SPEAR.get());"
                        + "output.accept(ARTIFICIAL_BEDROCK_BOW.get());"
                        + "output.accept(ARTIFICIAL_BEDROCK_PICKAXE.get());"),
                "creative tab must show artificial bedrock sword -> spear -> bow consecutively");
        assertEquals(1, items.split("output\\.accept\\(ARTIFICIAL_BEDROCK_SPEAR\\.get\\(\\)\\);", -1).length - 1,
                "artificial bedrock spear must appear exactly once in the creative tab");
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array) {
            values.add(element.getAsString());
        }
        return values;
    }
}
