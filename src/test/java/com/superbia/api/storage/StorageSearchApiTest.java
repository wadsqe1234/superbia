package com.superbia.api.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageSearchApiTest {
    private static final StorageSearchEntry IRON = new StorageSearchEntry("minecraft:iron_ingot", "\u94c1\u952d", "minecraft");

    @AfterEach
    void cleanUp() {
        StorageSearchApi.unregister("test-high");
        StorageSearchApi.unregister("test-low");
        StorageSearchApi.unregister("test-broken");
    }

    @Test
    void providersAreOptionalOrderedAndReplaceableById() {
        AtomicInteger calls = new AtomicInteger();
        StorageSearchApi.register("test-low", 200, (entry, query) -> {
            calls.incrementAndGet();
            return query.equals("td");
        });
        StorageSearchApi.register("test-high", 10, (entry, query) -> query.equals("tieding"));
        assertEquals(List.of("test-high", "test-low"), StorageSearchApi.providerIds());
        assertTrue(StorageSearchApi.matchesOptional(IRON, "tieding"));
        assertEquals(0, calls.get());
        assertTrue(StorageSearchApi.matchesOptional(IRON, "td"));
        assertEquals(1, calls.get());
        assertFalse(StorageSearchApi.matchesOptional(IRON, "iron"));
        assertEquals(2, calls.get());

        StorageSearchApi.register("test-high", 10, (entry, query) -> query.equals("replaced"));
        assertTrue(StorageSearchApi.matchesOptional(IRON, "replaced"));
        assertFalse(StorageSearchApi.matchesOptional(IRON, "tieding"));
        assertEquals(List.of("test-high", "test-low"), StorageSearchApi.providerIds());
        assertTrue(StorageSearchApi.unregister("test-high"));
        assertFalse(StorageSearchApi.unregister("test-high"));
    }

    @Test
    void brokenProviderIsIsolatedFromOtherProviders() {
        StorageSearchApi.register("test-broken", 1, (entry, query) -> {
            throw new IllegalStateException("broken optional provider");
        });
        StorageSearchApi.register("test-low", 2, (entry, query) -> query.equals("td"));
        assertTrue(StorageSearchApi.matchesOptional(IRON, "td"));
        assertFalse(StorageSearchApi.matchesOptional(IRON, "none"));
    }
}
