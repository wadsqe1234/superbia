package com.superbia.guide;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Origin Core's red name, creative order and dedicated guide entry. */
class PrideOriginCoreGuideTest {
    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void originCoreNameIsRegisteredInRed() throws IOException {
        String source = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        int start = source.indexOf("PRIDE_ORIGIN_CORE = ITEMS.register");
        int end = source.indexOf("// ── 盔甲", start);
        assertTrue(start >= 0 && end > start);
        String declaration = source.substring(start, end);
        assertTrue(declaration.contains("\"pride_origin_core\""));
        assertTrue(declaration.contains("DataComponents.ITEM_NAME"),
                "the display name must be overridden on the item");
        assertTrue(declaration.contains("Component.translatable(\"item.superbia.pride_origin_core\")"));
        assertTrue(declaration.contains("net.minecraft.ChatFormatting.RED"),
                "the Origin Core display name must be red");
    }

    @Test
    void creativeTabOrdersGalaxyThenUnstableThenOriginThenSuperbiaIngot() throws IOException {
        String source = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        String display = source.substring(source.indexOf(".displayItems("));
        List<String> accepted = new ArrayList<>();
        Matcher matcher = Pattern.compile("output\\.accept\\(([A-Z0-9_]+)\\.get\\(\\)\\)").matcher(display);
        while (matcher.find()) {
            accepted.add(matcher.group(1));
        }
        List<String> expected = List.of(
                "GALAXY_IN_JAR",
                "UNSTABLE_SUPERBIA_INGOT",
                "PRIDE_ORIGIN_CORE",
                "SUPERBIA_INGOT");
        assertTrue(Collections.indexOfSubList(accepted, expected) >= 0,
                "creative tab must show ... Galaxy in a Jar, Unstable Superbia Ingot, Origin Core, Superbia Ingot ...");
        assertEquals(1, Collections.frequency(accepted, "UNSTABLE_SUPERBIA_INGOT"));
        assertEquals(1, Collections.frequency(accepted, "PRIDE_ORIGIN_CORE"));
        assertEquals(1, Collections.frequency(accepted, "SUPERBIA_INGOT"));
    }

    @Test
    void dedicatedGuideEntrySitsInMaterialsImmediatelyAboveSuperbiaIngot() throws IOException {
        String materials = compact(Path.of("src/main/resources/data/superbia/guidebook/materials.json"));
        Matcher origin = Pattern.compile("\\{\"id\":\"origin_core\".*?\"order\":(\\d+)\\}").matcher(materials);
        assertTrue(origin.find(), "materials guide must contain a dedicated origin_core entry");
        String originEntry = origin.group();
        assertTrue(originEntry.contains("\"icon\":\"superbia:pride_origin_core\""));
        assertTrue(originEntry.contains("\"items\":[\"superbia:pride_origin_core\"]"));
        assertTrue(originEntry.contains("\"recipes\":[\"superbia:pride_origin_core\"]"));
        assertTrue(originEntry.contains("\"category\":\"materials\""));
        assertTrue(originEntry.contains("\"benyuanhexin\""), "pinyin alias is present after whitespace compaction");
        assertEquals("7", origin.group(1));

        Matcher superbia = Pattern.compile("\\{\"id\":\"superbia_material\".*?\"order\":(\\d+)\\}").matcher(materials);
        assertTrue(superbia.find());
        assertEquals("8", superbia.group(1), "Superbia Ingot must stay one slot below Origin Core");
        assertFalse(materials.contains("\"id\":\"virtual_world\""),
                "the Virtual Universe guide entry must be removed");
        // GuideData.visible sorts MATERIALS ascending by order then id, so 7 -> 8 puts
        // Origin Core immediately above the Superbia Ingot entry after Virtual Universe's removal.
        assertTrue(Integer.parseInt(origin.group(1)) < Integer.parseInt(superbia.group(1)));
        assertTrue(Files.isRegularFile(Path.of("src/main/resources/data/superbia/recipe/pride_origin_core.json")),
                "the guide recipe reference must point at the real Origin Core recipe");
    }

    @Test
    void guideTitleAndBodyAreLocalized() throws IOException {
        Path lang = Path.of("src/main/resources/assets/superbia/lang");
        String zh = read(lang.resolve("zh_cn.json"));
        String en = read(lang.resolve("en_us.json"));
        assertTrue(zh.contains("\"guide.superbia.origin_core.title\": \"本源核心\""));
        assertTrue(zh.contains("\"guide.superbia.origin_core.text\": \"由各种物质汇聚而成的终阶核心。"));
        assertTrue(zh.contains("它距离完美只差最后一步，是制作太虚本源之锭的关键材料。\""));
        assertTrue(en.contains("\"guide.superbia.origin_core.title\": \"Origin Core\""));
        assertTrue(en.contains("\"guide.superbia.origin_core.text\": \"An ultimate core forged from various kinds of matter."));
        assertTrue(en.contains("Only one final step from perfection, it is the key material for the Superbia Ingot.\""));
    }
}
