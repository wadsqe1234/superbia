package com.superbia.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 26.1.2 names smithing templates directly, so the artificial bedrock template follows that naming. */
class SmithingTemplateTextTest {
    private static JsonObject lang(String file) throws IOException {
        return JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/superbia/lang/" + file), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void templateUsesThe26NativeUpgradeNameAndShortAppliesToText() throws IOException {
        JsonObject zh = lang("zh_cn.json");
        JsonObject en = lang("en_us.json");
        String key = "item.superbia.artificial_bedrock_smithing_template";
        assertEquals("人造基岩升级", zh.get(key).getAsString());
        assertEquals("Artificial Bedrock Upgrade", en.get(key).getAsString());
        assertEquals("钻石装备", zh.get(key + ".applies_to").getAsString());
        assertEquals("Diamond equipment", en.get(key + ".applies_to").getAsString());
        // The base-slot hint lists the diamond and harness bases accepted by the 26-exclusive recipes.
        assertEquals("放入钻石装备、钻石马铠、狼铠、钻石鹦鹉螺铠或任意颜色的挽具",
                zh.get(key + ".base_slot_description").getAsString());
        assertEquals("Add diamond equipment, diamond horse armor, wolf armor, diamond nautilus armor or any harness",
                en.get(key + ".base_slot_description").getAsString());
    }
}
