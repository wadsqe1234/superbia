package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Core constants and tolerant enum lookups. */
class StorageSkeletonSmokeTest {
    @Test
    void storageLimitsMatchTheSpecification() {
        assertEquals(2048, StorageLimits.TYPES_PER_DRIVE);
        assertEquals(10, StorageLimits.MAX_DRIVES);
        assertEquals(20480, StorageLimits.MAX_TYPES_PER_CHANNEL);
        assertEquals(32, StorageLimits.MAX_NAME_CHARS);
        assertEquals(128, StorageLimits.MAX_NAME_BYTES);
        assertEquals(32, StorageLimits.MAX_PLAYER_NAME_CHARS);
        assertEquals(256, StorageLimits.MAX_WHITELIST);
        assertEquals(1024, StorageLimits.MAX_CHANNEL_LIST_ENTRIES);
        assertEquals(Long.MAX_VALUE, StorageLimits.MAX_TOTAL_COUNT);
        assertEquals(StorageLimits.TYPES_PER_DRIVE * StorageLimits.MAX_DRIVES, StorageLimits.MAX_TYPES_PER_CHANNEL);
    }

    @Test
    void accessModeLookupsAreTolerant() {
        assertArrayEquals(new AccessMode[] {AccessMode.PRIVATE, AccessMode.PUBLIC}, AccessMode.values());
        assertFalse(AccessMode.PRIVATE.isPublic());
        assertTrue(AccessMode.PUBLIC.isPublic());
        assertEquals("private", AccessMode.PRIVATE.serializedName());
        assertEquals("public", AccessMode.PUBLIC.serializedName());
        assertSame(AccessMode.PRIVATE, AccessMode.fromOrdinal(0));
        assertSame(AccessMode.PUBLIC, AccessMode.fromOrdinal(1));
        assertSame(AccessMode.PRIVATE, AccessMode.fromOrdinal(-1));
        assertSame(AccessMode.PRIVATE, AccessMode.fromOrdinal(2));
        assertSame(AccessMode.PRIVATE, AccessMode.fromOrdinal(Integer.MAX_VALUE));
        assertSame(AccessMode.PUBLIC, AccessMode.fromName("public"));
        assertSame(AccessMode.PUBLIC, AccessMode.fromName(" PUBLIC "));
        assertSame(AccessMode.PRIVATE, AccessMode.fromName("private"));
        assertSame(AccessMode.PRIVATE, AccessMode.fromName("PRIVATE"));
        assertSame(AccessMode.PRIVATE, AccessMode.fromName(null));
        assertSame(AccessMode.PRIVATE, AccessMode.fromName(""));
        assertSame(AccessMode.PRIVATE, AccessMode.fromName("friends"));
    }

    @Test
    void feedbackOrdinalsAreStableAndLangKeysAreLowercase() {
        String[] expected = {
                "OK", "INVALID_REQUEST", "NO_ACCESS", "NOT_OWNER", "CHANNEL_NOT_FOUND", "CHANNEL_EXISTS",
                "NAME_INVALID", "ALREADY_BOUND", "NOT_BOUND", "CHANNEL_IN_USE", "NOT_STORABLE", "NOTHING_HELD",
                "TYPES_FULL", "CHANNEL_FULL", "CURSOR_BLOCKED", "PLAYER_NOT_FOUND", "CANNOT_ADD_SELF",
                "ALREADY_WHITELISTED", "WHITELIST_FULL", "LOOKUP_PENDING", "CAPACITY_OVERFLOW", "DRIVE_INVALID",
                "DRIVE_DUPLICATE", "DRIVE_OCCUPIED", "ARRAY_BUSY", "INTERNAL_ERROR", "INVENTORY_FULL",
                "ITEM_NOT_FOUND"
        };
        StorageFeedback[] values = StorageFeedback.values();
        assertEquals(expected.length, values.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], values[i].name());
            assertEquals(i, values[i].ordinal());
            assertEquals("gui.superbia.storage.msg." + expected[i].toLowerCase(java.util.Locale.ROOT), values[i].langKey());
            assertSame(values[i], StorageFeedback.fromOrdinal(i));
        }
        assertSame(StorageFeedback.INVALID_REQUEST, StorageFeedback.fromOrdinal(-1));
        assertSame(StorageFeedback.INVALID_REQUEST, StorageFeedback.fromOrdinal(values.length));
        assertSame(StorageFeedback.INVALID_REQUEST, StorageFeedback.fromOrdinal(Integer.MAX_VALUE));
    }
}
