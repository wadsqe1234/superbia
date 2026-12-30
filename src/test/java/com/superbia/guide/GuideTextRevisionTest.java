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

    @Test
    void artificialBedrockAnimalArmorsAreCondensedIntoTheirOwnParagraph() throws IOException {
        JsonObject zh = lang("zh_cn.json");
        JsonObject en = lang("en_us.json");
        String zhText = zh.get("guide.superbia.artificial_bedrock_gear.text").getAsString();
        String enText = en.get("guide.superbia.artificial_bedrock_gear.text").getAsString();
        String zhTail = "单次最多只能对你造成 5 点伤害。人造基岩胸甲可以加装/拆除鞘翅。\n\n所有人造基岩动物铠甲都拥有较高的防护属性和无限的耐久度。";
        String enTail = "any damage that armour can reduce is capped at 5 points. The Artificial Bedrock Chestplate can have an Elytra installed or removed.\n\nAll Artificial Bedrock animal armors have high protection and infinite durability.";
        assertTrue(zhText.endsWith(zhTail), "zh guide must include the chestplate Elytra sentence before the animal-armor paragraph");
        assertTrue(enText.endsWith(enTail), "en guide must include the chestplate Elytra sentence before the animal-armor paragraph");
        assertFalse(zhText.contains("人造基岩矛"), "the Artificial Bedrock Spear has no dedicated guide description");
        assertFalse(enText.contains("Artificial Bedrock Spear"), "the Artificial Bedrock Spear has no dedicated guide description");
        assertFalse(zhText.contains("10 点攻击伤害"), "the old Chinese Artificial Bedrock Spear guide line must be gone");
        assertFalse(enText.contains("10 attack damage"), "the old English Artificial Bedrock Spear guide line must be gone");
        assertFalse(zhText.contains("此外"));
        assertFalse(enText.contains("can also be upgraded"));
        for (String removed : new String[]{"人造基岩马铠提供", "人造基岩狼铠除拥有", "人造基岩鹦鹉螺铠", "人造基岩挽具提供"}) {
            assertFalse(zhText.contains(removed), "old zh animal-armor detail must be gone: " + removed);
        }
        for (String removed : new String[]{"Artificial Bedrock Horse Armor grants", "Artificial Bedrock Wolf Armor matches",
                "Artificial Bedrock Nautilus Armor", "Artificial Bedrock Harness grants"}) {
            assertFalse(enText.contains(removed), "old en animal-armor detail must be gone: " + removed);
        }
    }
}
