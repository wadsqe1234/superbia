package com.superbia.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Packaged asset contract for the formed cooker model (no custom BER is required). */
class CookerAssetContractTest {
    private static JsonObject json(String path) throws Exception {
        var in = CookerAssetContractTest.class.getResourceAsStream(path);
        assertNotNull(in, path);
        try (in; var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void coreBlockstateSwitchesToLargeFormedModel() throws Exception {
        JsonObject variants = json("/assets/superbia/blockstates/nether_pressure_core.json").getAsJsonObject("variants");
        assertEquals("superbia:block/nether_pressure_core", variants.getAsJsonObject("formed=false").get("model").getAsString());
        assertEquals("superbia:block/nether_pressure_core_formed", variants.getAsJsonObject("formed=true").get("model").getAsString());
        assertNotNull(json("/assets/superbia/blockstates/nether_pressure_port.json"));
        assertNotNull(json("/assets/superbia/blockstates/nether_pressure_shell.json"));
    }

    @Test
    void formedModelCoversFullThreeByThreeByThreeBounds() throws Exception {
        JsonObject model = json("/assets/superbia/models/block/nether_pressure_core_formed.json");
        assertEquals("block/block", model.get("parent").getAsString());
        JsonArray elements = model.getAsJsonArray("elements");
        assertEquals(1, elements.size());
        JsonObject element = elements.get(0).getAsJsonObject();
        assertBounds(element.getAsJsonArray("from"), -16, -16, -16);
        assertBounds(element.getAsJsonArray("to"), 32, 32, 32);
        JsonObject textures = model.getAsJsonObject("textures");
        assertEquals("superbia:block/cooker_formed_top", textures.get("top").getAsString());
        assertEquals("superbia:block/cooker_formed_bottom", textures.get("bottom").getAsString());
        assertEquals("superbia:block/cooker_formed_side", textures.get("side").getAsString());
    }

    private static void assertBounds(JsonArray values, int x, int y, int z) {
        assertEquals(3, values.size());
        assertEquals(x, values.get(0).getAsInt());
        assertEquals(y, values.get(1).getAsInt());
        assertEquals(z, values.get(2).getAsInt());
    }
}
