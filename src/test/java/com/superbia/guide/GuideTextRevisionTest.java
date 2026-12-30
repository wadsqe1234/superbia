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

    @Test
    void artificialBedrockAnimalArmorsAreCondensedIntoTheirOwnParagraph() throws IOException {
        String zh = read("zh_cn.json");
        String en = read("en_us.json");
        String zhTail = "单次最多只能对你造成 5 点伤害。人造基岩胸甲可以加装/拆除鞘翅。\\n\\n所有人造基岩动物铠甲都拥有较高的防护属性和无限的耐久度。\"";
        String enTail = "any damage that armour can reduce is capped at 5 points. The Artificial Bedrock Chestplate can have an Elytra installed or removed.\\n\\nAll Artificial Bedrock animal armors have high protection and infinite durability.\"";
        assertTrue(zh.contains(zhTail), "zh animal-armor paragraph must be separate and condensed");
        assertTrue(en.contains(enTail), "en animal-armor paragraph must be separate and condensed");
        for (String removed : new String[]{"此外，钻石马铠", "人造基岩马铠提供 20 点护甲值", "人造基岩狼铠除拥有无限耐久外",
                "人造基岩鹦鹉螺铠", "人造基岩挽具提供"}) {
            assertFalse(zh.contains(removed), "old zh animal-armor detail must be gone: " + removed);
        }
        for (String removed : new String[]{"Diamond horse armor and wolf armor can also be upgraded",
                "Artificial Bedrock Horse Armor grants 20 armor", "Artificial Bedrock Wolf Armor matches vanilla wolf armor",
                "Artificial Bedrock Nautilus Armor", "Artificial Bedrock Harness grants"}) {
            assertFalse(en.contains(removed), "old en animal-armor detail must be gone: " + removed);
        }
    }
}
