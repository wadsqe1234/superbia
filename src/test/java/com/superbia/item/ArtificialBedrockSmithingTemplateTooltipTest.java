package com.superbia.item;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the Artificial Bedrock smithing template "Applies to" tooltip line. */
class ArtificialBedrockSmithingTemplateTooltipTest {
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(String file) throws IOException {
        return Files.readString(LANG.resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    void appliesToLineMatchesVanillaNetheriteUpgradeBrevity() throws IOException {
        String zh = read("zh_cn.json");
        String en = read("en_us.json");
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_smithing_template.applies_to\": \"钻石装备\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_smithing_template.applies_to\": \"Diamond equipment\""));
        assertFalse(zh.contains("钻石装备（工具、武器、盔甲）"));
        assertFalse(en.contains("Diamond equipment (tools, weapons, armour)"));
    }

    @Test
    void otherTemplateLinesRemainIntact() throws IOException {
        String zh = read("zh_cn.json");
        String en = read("en_us.json");
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_smithing_template.base_slot_description\": \"放入钻石装备、钻石马铠或狼铠\""));
        assertTrue(zh.contains("\"item.superbia.artificial_bedrock_smithing_template.ingredients\": \"人造基岩\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_smithing_template.base_slot_description\": \"Add diamond equipment, diamond horse armor or wolf armor\""));
        assertTrue(en.contains("\"item.superbia.artificial_bedrock_smithing_template.ingredients\": \"Artificial Bedrock\""));
    }
}
