package com.superbia.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.superbia.api.GuideEntry;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuidebookDataCodecTest {
    private static final Map<String, Integer> EXPECTED_ENTRIES = Map.of(
            "intro.json", 1,
            "machines.json", 5,
            "materials.json", 9,
            "utility.json", 3,
            "equipment.json", 5
    );

    @Test
    void migratedGuidebookJsonDecodesWithTargetIdentifierCodec() throws Exception {
        Map<String, GuideEntry> parsed = new LinkedHashMap<>();
        int total = 0;
        for (Map.Entry<String, Integer> expected : EXPECTED_ENTRIES.entrySet()) {
            String resource = "/data/superbia/guidebook/" + expected.getKey();
            try (Reader reader = new InputStreamReader(
                    GuidebookDataCodecTest.class.getResourceAsStream(resource), StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                JsonElement entriesElement = root.isJsonObject() && root.getAsJsonObject().has("entries")
                        ? root.getAsJsonObject().get("entries")
                        : root;
                List<GuideEntry> entries = GuideEntry.LIST_CODEC.parse(JsonOps.INSTANCE, entriesElement).getOrThrow();
                assertEquals(expected.getValue(), entries.size(), resource);
                for (GuideEntry entry : entries) {
                    assertNotNull(entry.id());
                    assertTrue(entry.icon() != null, entry.id());
                    assertTrue(parsed.put("superbia:" + entry.id(), entry) == null, "duplicate id " + entry.id());
                    total++;
                }
            }
        }
        assertEquals(23, total);
        assertEquals(23, parsed.size());
    }
}
