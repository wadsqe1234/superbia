package com.superbia.guide;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the round-137 guide text corrections. */
class GuideTextRevisionTest {
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(String file) throws IOException {
        return Files.readString(LANG.resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    void darkMatterMaceGuideMentionsHeldFallDamageImmunity() throws IOException {
        String zh = read("zh_cn.json");
        String en = read("en_us.json");
        assertTrue(zh.contains("人造暗物质重锤：比原版重锤伤害更高"));
        assertTrue(zh.contains("右键短暂蓄力后可以将自身弹射至高空，手持后可以免疫摔落伤害。"));
        assertTrue(en.contains("Artificial Dark Matter Mace: deals more damage than a vanilla mace"));
        assertTrue(en.contains("holding it in the main hand grants immunity to fall damage."));
    }

    @Test
    void originCoreGuideNoLongerListsEveryIngredient() throws IOException {
        String zh = read("zh_cn.json");
        String en = read("en_us.json");
        assertTrue(zh.contains("\"guide.superbia.origin_core.text\": \"由各种物质汇聚而成的终阶核心。它距离完美只差最后一步，是制作太虚本源之锭的关键材料。\""));
        assertTrue(en.contains("\"guide.superbia.origin_core.text\": \"An ultimate core forged from various kinds of matter. Only one final step from perfection, it is the key material for the Superbia Ingot.\""));
        for (String listed : new String[]{"九种核心", "微型人造黑洞", "人造暗物质", "罐中星系", "虚拟宇宙"}) {
            assertFalse(zh.substring(zh.indexOf("\"guide.superbia.origin_core.text\""),
                            zh.indexOf("\"guide.superbia.superbia_material.title\""))
                    .contains(listed), "Origin Core guide must not list " + listed);
        }
        for (String listed : new String[]{"nine Pride cores", "Tiny Artificial Black Hole", "Artificial Dark Matter",
                "Galaxy in a Jar", "Virtual Universe"}) {
            assertFalse(en.substring(en.indexOf("\"guide.superbia.origin_core.text\""),
                            en.indexOf("\"guide.superbia.superbia_material.title\""))
                    .contains(listed), "English Origin Core guide must not list " + listed);
        }
    }
}
