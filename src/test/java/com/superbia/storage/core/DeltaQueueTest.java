package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeltaQueueTest {
    private static List<String> entries(DeltaQueue queue) {
        List<String> seen = new ArrayList<>();
        queue.forEach((typeId, count) -> seen.add(typeId + "=" + count));
        assertEquals(queue.size(), seen.size());
        return seen;
    }

    @Test
    void emptyQueueHasNoPendingEntries() {
        DeltaQueue queue = new DeltaQueue();
        assertEquals(0, queue.size());
        assertTrue(queue.isEmpty());
        assertFalse(queue.containsKey(0));
        assertFalse(queue.containsKey(-1));
        assertEquals(0L, queue.get(0));
        assertEquals(0L, queue.get(-1));
        assertEquals(0L, queue.remove(0));
        assertEquals(0L, queue.remove(-5));
        assertArrayEquals(new int[0], queue.keys());
        assertTrue(entries(queue).isEmpty());
        queue.clear();
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.size());
    }

    @Test
    void zeroIsStoredAsADeletionMarker() {
        DeltaQueue queue = new DeltaQueue();
        queue.put(3, 0L);
        assertEquals(1, queue.size());
        assertFalse(queue.isEmpty());
        assertTrue(queue.containsKey(3));
        assertEquals(0L, queue.get(3));
        assertArrayEquals(new int[] {3}, queue.keys());
        assertEquals(List.of("3=0"), entries(queue));

        queue.put(4, 5L);
        assertEquals(2, queue.size());
        assertEquals(0L, queue.get(3));
        assertEquals(5L, queue.get(4));
        assertEquals(List.of("3=0", "4=5"), entries(queue));

        // Removing a stored tombstone returns zero but also removes the entry itself.
        assertEquals(0L, queue.remove(3));
        assertFalse(queue.containsKey(3));
        assertEquals(1, queue.size());
        assertTrue(queue.containsKey(4));
        assertEquals(5L, queue.get(4));
        assertArrayEquals(new int[] {4}, queue.keys());
        assertEquals(0L, queue.remove(3));
        assertEquals(1, queue.size());
    }

    @Test
    void overwriteKeepsFinalCountAndInsertionOrder() {
        DeltaQueue queue = new DeltaQueue();
        queue.put(5, 1L);
        queue.put(7, 2L);
        queue.put(5, 0L);
        assertEquals(2, queue.size());
        assertEquals(0L, queue.get(5));
        assertEquals(2L, queue.get(7));
        assertTrue(queue.containsKey(5));
        assertArrayEquals(new int[] {5, 7}, queue.keys());
        assertEquals(List.of("5=0", "7=2"), entries(queue));

        queue.put(7, 9L);
        queue.put(5, 42L);
        assertArrayEquals(new int[] {5, 7}, queue.keys());
        assertEquals(42L, queue.get(5));
        assertEquals(9L, queue.get(7));
        assertEquals(List.of("5=42", "7=9"), entries(queue));

        queue.put(5, Long.MAX_VALUE);
        queue.put(7, 0L);
        assertArrayEquals(new int[] {5, 7}, queue.keys());
        assertEquals(Long.MAX_VALUE, queue.get(5));
        assertEquals(0L, queue.get(7));
        assertTrue(queue.containsKey(7));

        queue.put(1, 3L);
        assertArrayEquals(new int[] {5, 7, 1}, queue.keys());
        assertEquals(List.of("5=" + Long.MAX_VALUE, "7=0", "1=3"), entries(queue));
        assertEquals(3, queue.size());
    }

    @Test
    void drainingInKeyOrderEmptiesTheQueue() {
        DeltaQueue queue = new DeltaQueue();
        queue.put(10, 1L);
        queue.put(2, 0L);
        queue.put(7, 3L);
        queue.put(4, 0L);
        queue.put(10, 8L);
        int[] expectedKeys = {10, 2, 7, 4};
        long[] expectedValues = {8L, 0L, 3L, 0L};
        assertArrayEquals(expectedKeys, queue.keys());
        assertEquals(List.of("10=8", "2=0", "7=3", "4=0"), entries(queue));

        int remaining = 4;
        for (int i = 0; i < expectedKeys.length; i++) {
            int typeId = expectedKeys[i];
            assertTrue(queue.containsKey(typeId));
            assertEquals(expectedValues[i], queue.get(typeId));
            assertEquals(expectedValues[i], queue.remove(typeId));
            remaining--;
            assertEquals(remaining, queue.size());
            assertFalse(queue.containsKey(typeId));
            assertEquals(0L, queue.get(typeId));
            assertEquals(0L, queue.remove(typeId));
            assertEquals(remaining, queue.size());
        }
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.keys().length);
        assertTrue(entries(queue).isEmpty());
    }

    @Test
    void keysAreACopyAndClearAllowsReuse() {
        DeltaQueue queue = new DeltaQueue();
        queue.put(0, 0L);
        queue.put(Integer.MAX_VALUE, Long.MAX_VALUE);
        queue.put(3, 7L);
        int[] keys = queue.keys();
        assertArrayEquals(new int[] {0, Integer.MAX_VALUE, 3}, keys);
        keys[0] = -99;
        assertArrayEquals(new int[] {0, Integer.MAX_VALUE, 3}, queue.keys());
        assertTrue(queue.containsKey(0));
        assertEquals(0L, queue.get(0));

        queue.clear();
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.size());
        assertEquals(0, queue.keys().length);
        assertTrue(entries(queue).isEmpty());
        assertFalse(queue.containsKey(0));
        assertFalse(queue.containsKey(Integer.MAX_VALUE));
        assertEquals(0L, queue.get(Integer.MAX_VALUE));

        queue.put(3, 0L);
        assertTrue(queue.containsKey(3));
        assertEquals(0L, queue.get(3));
        queue.put(3, 12L);
        assertEquals(12L, queue.get(3));
        assertEquals(1, queue.size());
        assertEquals(List.of("3=12"), entries(queue));
    }

    @Test
    void negativeTypeIdsAndNegativeCountsAreRejected() {
        DeltaQueue queue = new DeltaQueue();
        assertThrows(IllegalArgumentException.class, () -> queue.put(-1, 1L));
        assertThrows(IllegalArgumentException.class, () -> queue.put(Integer.MIN_VALUE, 0L));
        assertThrows(IllegalArgumentException.class, () -> queue.put(1, -1L));
        assertThrows(IllegalArgumentException.class, () -> queue.put(1, Long.MIN_VALUE));
        assertThrows(IllegalArgumentException.class, () -> queue.put(-5, Long.MAX_VALUE));
        assertTrue(queue.isEmpty());
        assertEquals(0, queue.keys().length);

        queue.put(0, 0L);
        queue.put(Integer.MAX_VALUE, Long.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> queue.put(0, -5L));
        assertThrows(IllegalArgumentException.class, () -> queue.put(Integer.MAX_VALUE, -1L));
        assertThrows(IllegalArgumentException.class, () -> queue.put(-1, 5L));
        assertEquals(2, queue.size());
        assertTrue(queue.containsKey(0));
        assertEquals(0L, queue.get(0));
        assertTrue(queue.containsKey(Integer.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, queue.get(Integer.MAX_VALUE));
        assertEquals(0L, queue.get(-1));
        assertFalse(queue.containsKey(-1));
        assertEquals(0L, queue.remove(Integer.MIN_VALUE));

        queue.put(1, 0L);
        queue.put(1, 7L);
        queue.put(1, 0L);
        assertTrue(queue.containsKey(1));
        assertEquals(0L, queue.get(1));
        assertEquals(3, queue.size());
    }
}
