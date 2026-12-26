package com.superbia.api;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps the restored read-only machine API binary shape aligned with the upstream v1 surface. */
class PublicMachineApiTest {
    @Test
    void machineApiKeepsUpstreamVersionAndSignatures() throws Exception {
        assertEquals(1, SuperbiaApi.API_VERSION);
        assertEquals(List.class, SuperbiaMachines.class.getMethod("originAnalystConversions").getReturnType());
        assertEquals(int.class, SuperbiaMachines.class.getMethod("compressorItemsPerOutput").getReturnType());
        assertEquals(int.class, SuperbiaMachines.class.getMethod("originAnalystItemsPerCore").getReturnType());
    }

    @Test
    void conversionRecordCarriesMaterialAndCoreItems() {
        assertTrue(SuperbiaMachines.Conversion.class.isRecord());
        RecordComponent[] components = SuperbiaMachines.Conversion.class.getRecordComponents();
        assertEquals(2, components.length);
        assertEquals("material", components[0].getName());
        assertEquals("core", components[1].getName());
        assertEquals("net.minecraft.world.item.Item", components[0].getType().getName());
        assertEquals("net.minecraft.world.item.Item", components[1].getType().getName());
    }
}
