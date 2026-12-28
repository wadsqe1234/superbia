package com.superbia.guide;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the R3 guide text corrections, independent of JSON key order. */
class GuideTextRevisionTest {
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static JsonObject lang(String file) throws IOException {
        return JsonParser.parseString(Files.readString(LANG.resolve(file), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void darkMatterMaceGuideMentionsHeldFallDamageImmunity() throws IOException {
        JsonObject zh = lang("zh_cn.json");
        JsonObject en = lang("en_us.json");
        String zhText = zh.get("guide.superbia.artificial_dark_matter_weapons.text").getAsString();
        String enText = en.get("guide.superbia.artificial_dark_matter_weapons.text").getAsString();
        assertTrue(zhText.contains("人造暗物质重锤：比原版重锤伤害更高"));
        assertTrue(zhText.contains("右键短暂蓄力后可以将自身弹射至高空，手持后可以免疫摔落伤害。"));
        assertTrue(enText.contains("Artificial Dark Matter Mace: deals more damage than a vanilla mace"));
        assertTrue(enText.contains("holding it in the main hand grants immunity to fall damage."));
    }

    @Test
    void originCoreGuideNoLongerListsEveryIngredient() throws IOException {
        JsonObject zh = lang("zh_cn.json");
        JsonObject en = lang("en_us.json");
        String zhText = zh.get("guide.superbia.origin_core.text").getAsString();
        String enText = en.get("guide.superbia.origin_core.text").getAsString();
        assertEquals("由各种物质汇聚而成的终阶核心。它距离完美只差最后一步，是制作太虚本源之锭的关键材料。", zhText);
        assertEquals("An ultimate core forged from various kinds of matter. Only one final step from perfection, it is the key material for the Superbia Ingot.", enText);
        for (String listed : new String[]{"九种核心", "微型人造黑洞", "人造暗物质", "罐中星系", "虚拟宇宙"}) {
            assertFalse(zhText.contains(listed), "Origin Core guide must not list " + listed);
        }
        for (String listed : new String[]{"nine Pride cores", "Tiny Artificial Black Hole", "Artificial Dark Matter",
                "Galaxy in a Jar", "Virtual Universe"}) {
            assertFalse(enText.contains(listed), "English Origin Core guide must not list " + listed);
        }
    }
}
