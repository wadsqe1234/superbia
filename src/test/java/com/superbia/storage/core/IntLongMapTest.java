package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntLongMapTest {
    private static Map<Integer, Long> entries(IntLongMap map) {
        Map<Integer, Long> seen = new HashMap<>();
        int[] visits = {0};
        map.forEach((key, value) -> {
            visits[0]++;
            assertTrue(value > 0L, "forEach must only expose positive values");
            assertTrue(seen.put(key, value) == null, "forEach visited a duplicate key " + key);
        });
        assertEquals(visits[0], map.size());
        assertEquals(map.size(), seen.size());
        return seen;
    }

    private static void assertKeysMatch(IntLongMap map, Map<Integer, Long> model) {
        int[] keys = map.keys();
        assertEquals(model.size(), keys.length);
        assertEquals(map.size(), keys.length);
        Set<Integer> unique = new HashSet<>();
        for (int key : keys) {
            assertTrue(unique.add(key), "duplicate key in keys(): " + key);
            assertTrue(model.containsKey(key), "unexpected key in keys(): " + key);
            assertEquals(model.get(key).longValue(), map.get(key));
            assertTrue(map.containsKey(key));
            assertTrue(map.get(key) > 0L);
        }
        assertEquals(model, entries(map));
    }

    @Test
    void emptyMapHasNoEntries() {
        IntLongMap map = new IntLongMap();
        assertEquals(0, map.size());
        assertTrue(map.isEmpty());
        for (int key : new int[] {-1, -2, Integer.MIN_VALUE, 0, 1, Integer.MAX_VALUE}) {
            assertEquals(0L, map.get(key));
            assertFalse(map.containsKey(key));
        }
        assertEquals(0, map.keys().length);
        assertTrue(entries(map).isEmpty());
        assertEquals(0L, map.remove(1));
        assertEquals(0L, map.remove(-1));
        assertEquals(0, map.size());
        map.clear();
        assertTrue(map.isEmpty());
        assertEquals(0, map.keys().length);
    }

    @Test
    void putGetUpdateAndRemove() {
        IntLongMap map = new IntLongMap();
        assertEquals(0L, map.put(1, 100L));
        assertFalse(map.isEmpty());
        assertEquals(1, map.size());
        assertTrue(map.containsKey(1));
        assertEquals(100L, map.get(1));
        assertEquals(100L, map.put(1, 200L));
        assertEquals(1, map.size());
        assertEquals(200L, map.get(1));
        assertEquals(0L, map.put(2, 1L));
        assertEquals(0L, map.put(Integer.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(3, map.size());
        assertEquals(Long.MAX_VALUE, map.get(Integer.MAX_VALUE));
        assertEquals(200L, map.remove(1));
        assertEquals(0L, map.remove(1));
        assertEquals(0L, map.get(1));
        assertFalse(map.containsKey(1));
        assertEquals(2, map.size());
        assertEquals(1L, map.get(2));
        assertEquals(Long.MAX_VALUE, map.get(Integer.MAX_VALUE));
    }

    @Test
    void zeroAndNegativeValuesAreRejected() {
        IntLongMap map = new IntLongMap();
        for (long bad : new long[] {0L, -1L, Long.MIN_VALUE, -1000L}) {
            assertThrows(IllegalArgumentException.class, () -> map.put(1, bad));
            assertThrows(IllegalArgumentException.class, () -> map.put(0, bad));
        }
        assertTrue(map.isEmpty());
        assertEquals(0, map.keys().length);
        assertEquals(0L, map.put(5, 9L));
        for (long bad : new long[] {0L, -1L, Long.MIN_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> map.put(5, bad));
        }
        assertEquals(1, map.size());
        assertEquals(9L, map.get(5));
        assertEquals(9L, map.remove(5));
        assertTrue(map.isEmpty());
    }

    @Test
    void negativeKeysAreAbsentAndCannotBeStored() {
        IntLongMap map = new IntLongMap();
        assertEquals(0L, map.put(0, 7L));
        for (int badKey : new int[] {-1, -2, -3, Integer.MIN_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> map.put(badKey, 1L));
            assertEquals(0L, map.get(badKey));
            assertFalse(map.containsKey(badKey));
            assertEquals(0L, map.remove(badKey));
        }
        assertEquals(1, map.size());
        assertEquals(7L, map.get(0));
        assertEquals(0L, map.put(Integer.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(0L, map.put(Integer.MAX_VALUE - 1, 3L));
        assertEquals(Long.MAX_VALUE, map.get(Integer.MAX_VALUE));
        assertEquals(3L, map.get(Integer.MAX_VALUE - 1));
        assertEquals(3, map.size());
        assertTrue(map.containsKey(0));
    }

    @Test
    void manyKeysForceRepeatedGrowth() {
        IntLongMap map = new IntLongMap();
        int count = 10_000;
        Map<Integer, Long> model = new HashMap<>();
        for (int i = 0; i < count; i++) {
            int key = i;
            long value = i + 1L;
            assertEquals(0L, map.put(key, value));
            model.put(key, value);
            assertEquals(i + 1, map.size());
        }
        assertKeysMatch(map, model);
        for (int key = count - 1; key >= 0; key--) {
            long old = key + 1L;
            long updated = old * 3L + key;
            assertEquals(old, map.put(key, updated));
            model.put(key, updated);
        }
        assertEquals(count, map.size());
        assertKeysMatch(map, model);
        for (int i = 0; i < count; i += 2) {
            assertEquals(model.remove(i).longValue(), map.remove(i));
        }
        assertFalse(map.containsKey(0));
        assertEquals(count / 2, map.size());
        assertKeysMatch(map, model);
        for (int i = 0; i < count; i += 2) {
            long value = 7L * (i + 1L);
            assertEquals(0L, map.put(i, value));
            model.put(i, value);
        }
        assertEquals(count, map.size());
        assertKeysMatch(map, model);
    }

    @Test
    void massDeleteAndReinsertOverTombstones() {
        IntLongMap map = new IntLongMap();
        int rounds = 24;
        int perRound = 3000;
        for (int round = 0; round < rounds; round++) {
            int base = round * perRound;
            for (int i = 0; i < perRound; i++) {
                assertEquals(0L, map.put(base + i, i + 1L));
            }
            assertEquals(perRound, map.size());
            for (int i = 0; i < perRound; i += 2) {
                assertEquals(i + 1L, map.remove(base + i));
                assertFalse(map.containsKey(base + i));
            }
            assertEquals(perRound / 2, map.size());
            for (int i = 0; i < perRound; i += 2) {
                long reinserted = (i + 1L) * 1000L;
                assertEquals(0L, map.put(base + i, reinserted));
                assertEquals(reinserted, map.get(base + i));
            }
            assertEquals(perRound, map.size());
            for (int i = 1; i < perRound; i += 2) {
                assertEquals(i + 1L, map.put(base + i, i + 2L));
            }
            for (int i = 0; i < perRound; i++) {
                long expected = (i & 1) == 0 ? (i + 1L) * 1000L : i + 2L;
                assertEquals(expected, map.get(base + i));
            }
            for (int i = 0; i < perRound; i++) {
                long expected = (i & 1) == 0 ? (i + 1L) * 1000L : i + 2L;
                assertEquals(expected, map.remove(base + i));
            }
            assertTrue(map.isEmpty());
            assertEquals(0, map.size());
            assertEquals(0, map.keys().length);
        }
        assertEquals(0L, map.put(123, 456L));
        assertEquals(456L, map.get(123));
        assertEquals(1, map.size());
        assertEquals(456L, map.remove(123));
        assertTrue(map.isEmpty());
    }

    @Test
    void deleteThenReinsertOverwritesAndLeavesNeighboursIntact() {
        IntLongMap map = new IntLongMap();
        map.put(10, 1L);
        map.put(11, 2L);
        map.put(12, 3L);
        assertEquals(2L, map.remove(11));
        assertEquals(0L, map.get(11));
        assertFalse(map.containsKey(11));
        assertEquals(1L, map.get(10));
        assertEquals(3L, map.get(12));
        assertEquals(0L, map.put(11, 22L));
        assertEquals(22L, map.get(11));
        assertEquals(3, map.size());
        assertEquals(1L, map.get(10));
        assertEquals(22L, map.get(11));
        assertEquals(3L, map.get(12));
        assertEquals(22L, map.remove(11));
        assertEquals(0L, map.put(11, 33L));
        assertEquals(33L, map.get(11));
        Map<Integer, Long> expected = Map.of(10, 1L, 11, 33L, 12, 3L);
        assertKeysMatch(map, expected);
    }

    @Test
    void keysReturnsIndependentCopyAndClearResetsTheMap() {
        IntLongMap map = new IntLongMap();
        for (int i = 0; i < 100; i++) {
            map.put(i, i + 1L);
        }
        for (int i = 0; i < 100; i += 3) {
            map.remove(i);
        }
        int sizeBefore = map.size();
        int[] keys = map.keys();
        assertEquals(sizeBefore, keys.length);
        Arrays.fill(keys, -77);
        assertEquals(sizeBefore, map.size());
        assertEquals(sizeBefore, map.keys().length);
        assertEquals(2L, map.get(1));
        map.clear();
        assertTrue(map.isEmpty());
        assertEquals(0, map.size());
        assertEquals(0, map.keys().length);
        assertTrue(entries(map).isEmpty());
        assertEquals(0L, map.get(1));
        assertFalse(map.containsKey(1));
        for (int i = 0; i < 100; i++) {
            long value = (i + 1L) * 11L;
            assertEquals(0L, map.put(i, value));
        }
        assertEquals(100, map.size());
        assertEquals(1100L, map.get(99));
        assertEquals(11L, map.get(0));
    }

    @Test
    void randomOperationsMatchAReferenceModel() {
        Random random = new Random(0x1A2B3C4DL);
        IntLongMap map = new IntLongMap();
        Map<Integer, Long> model = new HashMap<>();
        for (int step = 0; step < 20_000; step++) {
            int key = random.nextInt(420) - 20;
            int action = random.nextInt(100);
            if (action < 45) {
                final long value = random.nextInt(12) == 0
                        ? Long.MAX_VALUE - random.nextInt(7)
                        : 1L + random.nextInt(1_000_000);
                if (key < 0) {
                    assertThrows(IllegalArgumentException.class, () -> map.put(key, value));
                } else {
                    Long previous = model.put(key, value);
                    long expectedPrevious = previous == null ? 0L : previous;
                    assertEquals(expectedPrevious, map.put(key, value));
                }
            } else if (action < 72) {
                Long previous = model.remove(key);
                long expectedPrevious = previous == null ? 0L : previous;
                assertEquals(expectedPrevious, map.remove(key));
            } else if (action < 77) {
                map.clear();
                model.clear();
            } else if (action < 90) {
                long expected = model.getOrDefault(key, 0L);
                assertEquals(expected, map.get(key));
                assertEquals(model.containsKey(key), map.containsKey(key));
            } else {
                int target = key < 0 ? -key : key;
                Long previous = model.put(target, Long.MAX_VALUE);
                assertEquals(previous == null ? 0L : previous, map.put(target, Long.MAX_VALUE));
            }
            assertEquals(model.size(), map.size());
            assertEquals(model.isEmpty(), map.isEmpty());
            if (step % 53 == 0) {
                assertKeysMatch(map, model);
            }
        }
        assertKeysMatch(map, model);
    }
}
