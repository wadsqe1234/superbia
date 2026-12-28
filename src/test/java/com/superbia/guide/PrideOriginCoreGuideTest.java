package com.superbia.guide;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Origin Core red name, creative order and dedicated guide entry. */
class PrideOriginCoreGuideTest {
    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void originCoreNameIsRegisteredInThe26RedNameHook() throws IOException {
        String names = read(Path.of("src/main/java/com/superbia/event/ItemNames.java"));
        assertTrue(names.contains("red(event, ModItems.PRIDE_ORIGIN_CORE.get(), \"item.superbia.pride_origin_core\");"),
                "26 red names are applied in ItemNames, not via Item.Properties.ITEM_NAME");
        String source = read(Path.of("src/main/java/com/superbia/ModItems.java"));
        assertTrue(source.contains("PRIDE_ORIGIN_CORE = ITEMS.registerSimpleItem(\n            \"pride_origin_core\""));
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
        assertEquals("8", origin.group(1));

        Matcher superbia = Pattern.compile("\\{\"id\":\"superbia_material\".*?\"order\":(\\d+)\\}").matcher(materials);
        assertTrue(superbia.find());
        assertEquals("9", superbia.group(1), "Superbia Ingot must move down one slot to make room above it");
        Matcher virtual = Pattern.compile("\\{\"id\":\"virtual_world\".*?\"order\":(\\d+)\\}").matcher(materials);
        assertTrue(virtual.find());
        assertEquals("7", virtual.group(1));
        assertTrue(Integer.parseInt(virtual.group(1)) < Integer.parseInt(origin.group(1))
                && Integer.parseInt(origin.group(1)) < Integer.parseInt(superbia.group(1)));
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
