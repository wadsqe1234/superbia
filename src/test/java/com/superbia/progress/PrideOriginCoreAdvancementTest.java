package com.superbia.progress;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM data checks for the Origin Core advancement and its reparented Superbia Ingot child. */
class PrideOriginCoreAdvancementTest {
    private static final Path ADVANCEMENTS =
            Path.of("src/main/resources/data/superbia/advancement/progress");
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void originCoreUnlocksOnObtainingTheItemUnderVirtualUniverse() throws IOException {
        String advancement = compact(ADVANCEMENTS.resolve("origincore.json"));
        assertTrue(advancement.contains("\"parent\":\"superbia:progress/virtualuniverse\""),
                "Origin Core must be a child of Virtual Universe");
        assertTrue(advancement.contains("\"icon\":{\"id\":\"superbia:pride_origin_core\"}"),
                "the advancement icon is the Origin Core itself");
        assertTrue(advancement.contains(
                "\"title\":{\"translate\":\"advancements.superbia.progress.origincore.title\"}"));
        assertTrue(advancement.contains(
                "\"description\":{\"translate\":\"advancements.superbia.progress.origincore.description\"}"));
        assertTrue(advancement.contains("\"frame\":\"goal\""));
        assertTrue(advancement.contains("\"show_toast\":true"));
        assertTrue(advancement.contains("\"announce_to_chat\":true"));
        assertTrue(advancement.contains("\"hidden\":false"));
        assertTrue(advancement.contains("\"trigger\":\"minecraft:inventory_changed\""),
                "obtaining the item must be what unlocks the advancement");
        assertTrue(advancement.contains("\"items\":[{\"items\":\"superbia:pride_origin_core\"}]"),
                "the inventory_changed criterion must specifically require the Origin Core");
    }

    @Test
    void superbiaIngotAdvancementNowFollowsOriginCore() throws IOException {
        String stable = compact(ADVANCEMENTS.resolve("stableingot.json"));
        assertTrue(stable.contains("\"parent\":\"superbia:progress/origincore\""));
        assertTrue(stable.contains("\"icon\":{\"id\":\"superbia:superbia_ingot\"}"));
        assertTrue(stable.contains("\"items\":[{\"items\":\"superbia:superbia_ingot\"}]"));
    }

    @Test
    void displayOrderPlacesOriginCoreBetweenVirtualUniverseAndUnstableIngot() throws IOException {
        String mixin = read(Path.of("src/main/java/com/superbia/mixin/MixinAdvancementOrder.java"));
        int virtual = mixin.indexOf("\"superbia:progress/virtualuniverse\"");
        int origin = mixin.indexOf("\"superbia:progress/origincore\"");
        int unstable = mixin.indexOf("\"superbia:progress/unstableingot\"");
        assertTrue(virtual >= 0 && origin > virtual && unstable > origin,
                "Origin Core should be ordered after Virtual Universe and before the unstable-ingot branch");
    }

    @Test
    void advancementTitleAndDescriptionAreLocalized() throws IOException {
        String zh = read(LANG.resolve("zh_cn.json"));
        String en = read(LANG.resolve("en_us.json"));
        assertTrue(zh.contains("\"advancements.superbia.progress.origincore.title\": \"本源核心\""));
        assertTrue(zh.contains("\"advancements.superbia.progress.origincore.description\": \"迈向完美\""));
        assertTrue(en.contains("\"advancements.superbia.progress.origincore.title\": \"Origin Core\""));
        assertTrue(en.contains("\"advancements.superbia.progress.origincore.description\": \"Toward perfection\""));
        String keyPrefix = "\"advancements.superbia.progress.origincore.";
        assertEquals(2, zh.split(java.util.regex.Pattern.quote(keyPrefix), -1).length - 1);
        assertEquals(2, en.split(java.util.regex.Pattern.quote(keyPrefix), -1).length - 1,
                "both language files must define exactly the title and description keys");
    }
}
