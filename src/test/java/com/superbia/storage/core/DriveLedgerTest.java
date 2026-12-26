package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriveLedgerTest {
    private static UUID id(int n) {
        return new UUID(0x5B00000000000000L, n);
    }

    private static Map<Integer, Long> entries(DriveLedger ledger) {
        Map<Integer, Long> seen = new HashMap<>();
        ledger.forEach((typeId, count) -> {
            assertTrue(typeId >= 0);
            assertTrue(count > 0L);
            assertTrue(seen.put(typeId, count) == null, "duplicate type visited: " + typeId);
        });
        assertEquals(ledger.typeCount(), seen.size());
        return seen;
    }

    @Test
    void emptyDriveHasZeroUsage() {
        DriveLedger drive = new DriveLedger(id(1));
        assertEquals(id(1), drive.id());
        assertEquals(0, drive.typeCount());
        assertEquals(0L, drive.totalCount());
        assertEquals(0L, drive.revision());
        assertTrue(drive.hasFreeTypeSlot());
        assertEquals(StorageLimits.TYPES_PER_DRIVE, drive.freeTypeSlots());
        for (int typeId : new int[] {-1, 0, 1, 2047, 2048, Integer.MAX_VALUE}) {
            assertEquals(0L, drive.get(typeId));
            assertFalse(drive.hasType(typeId));
        }
        assertTrue(entries(drive).isEmpty());
        DriveLedger restored = new DriveLedger(id(2), 99L);
        assertEquals(99L, restored.revision());
        assertEquals(0L, new DriveLedger(id(3), -5L).revision());
        assertThrows(NullPointerException.class, () -> new DriveLedger(null));
    }

    @Test
    void addAccumulatesAndRejectsInvalidArguments() {
        DriveLedger drive = new DriveLedger(id(1));
        assertEquals(10L, drive.add(5, 10L));
        assertEquals(10L, drive.get(5));
        assertTrue(drive.hasType(5));
        assertEquals(1, drive.typeCount());
        assertEquals(10L, drive.totalCount());
        assertEquals(1L, drive.revision());
        assertEquals(7L, drive.add(5, 7L));
        assertEquals(17L, drive.get(5));
        assertEquals(1, drive.typeCount());
        assertEquals(17L, drive.totalCount());
        assertEquals(2L, drive.revision());
        assertEquals(3L, drive.add(0, 3L));
        assertEquals(1L, drive.add(Integer.MAX_VALUE, 1L));
        assertEquals(3, drive.typeCount());
        assertEquals(21L, drive.totalCount());
        assertEquals(2045, drive.freeTypeSlots());
        Map<Integer, Long> expected = Map.of(0, 3L, 5, 17L, Integer.MAX_VALUE, 1L);
        assertEquals(expected, entries(drive));

        long revision = drive.revision();
        long total = drive.totalCount();
        assertEquals(0L, drive.add(-1, 5L));
        assertEquals(0L, drive.add(Integer.MIN_VALUE, Long.MAX_VALUE));
        assertEquals(0L, drive.add(5, 0L));
        assertEquals(0L, drive.add(5, -1L));
        assertEquals(0L, drive.add(6, Long.MIN_VALUE));
        assertEquals(revision, drive.revision());
        assertEquals(total, drive.totalCount());
        assertEquals(expected, entries(drive));
        assertEquals(0L, drive.get(6));
        assertFalse(drive.hasType(6));
    }

    @Test
    void fillsAllTypeSlotsAndThenRejectsOnlyNewTypes() {
        DriveLedger drive = new DriveLedger(id(1));
        long expectedTotal = 0L;
        for (int typeId = 0; typeId < StorageLimits.TYPES_PER_DRIVE; typeId++) {
            long amount = typeId + 1L;
            assertEquals(amount, drive.add(typeId, amount));
            expectedTotal += amount;
        }
        assertEquals(2048, drive.typeCount());
        assertEquals(expectedTotal, drive.totalCount());
        assertEquals(0, drive.freeTypeSlots());
        assertFalse(drive.hasFreeTypeSlot());
        assertEquals(2048L, drive.revision());
        Map<Integer, Long> full = entries(drive);

        long revision = drive.revision();
        assertEquals(0L, drive.add(2048, 1L));
        assertEquals(0L, drive.add(2049, 1000L));
        assertEquals(0L, drive.add(Integer.MAX_VALUE, Long.MAX_VALUE));
        assertEquals(revision, drive.revision());
        assertEquals(expectedTotal, drive.totalCount());
        assertEquals(full, entries(drive));

        assertEquals(50L, drive.add(0, 50L));
        assertEquals(77L, drive.add(2047, 77L));
        assertEquals(100L, drive.add(1234, 100L));
        assertEquals(2048, drive.typeCount());
        assertEquals(expectedTotal + 227L, drive.totalCount());
        assertEquals(full.get(0) + 50L, drive.get(0));
        assertEquals(full.get(2047) + 77L, drive.get(2047));
        assertEquals(3L, drive.revision() - revision);

        // A partial removal keeps the type slot occupied; a full removal frees it for exactly one new type.
        assertEquals(50L, drive.remove(0, 50L));
        assertEquals(1L, drive.get(0));
        assertEquals(2048, drive.typeCount());
        assertEquals(0L, drive.add(2048, 5L));
        assertEquals(1L, drive.remove(0, 1L));
        assertEquals(0L, drive.get(0));
        assertFalse(drive.hasType(0));
        assertEquals(2047, drive.typeCount());
        assertEquals(1, drive.freeTypeSlots());
        assertTrue(drive.hasFreeTypeSlot());
        assertEquals(5L, drive.add(2048, 5L));
        assertEquals(2048, drive.typeCount());
        assertFalse(drive.hasFreeTypeSlot());
        assertEquals(0L, drive.add(2049, 5L));
        assertEquals(0L, drive.add(0, 5L));
        assertEquals(2048, drive.typeCount());
        assertEquals(2048, entries(drive).size());
    }

    @Test
    void saturatesAtLongMaxValueWithoutOverflow() {
        DriveLedger drive = new DriveLedger(id(1));
        long near = Long.MAX_VALUE - 5L;
        assertEquals(near, drive.add(1, near));
        assertEquals(near, drive.get(1));
        assertEquals(near, drive.totalCount());
        assertEquals(5L, drive.add(1, 10L));
        assertEquals(Long.MAX_VALUE, drive.get(1));
        assertEquals(Long.MAX_VALUE, drive.totalCount());
        long revision = drive.revision();
        assertEquals(0L, drive.add(1, 1L));
        assertEquals(0L, drive.add(1, Long.MAX_VALUE));
        assertEquals(0L, drive.add(2, 1L));
        assertEquals(0L, drive.add(2, Long.MAX_VALUE));
        assertEquals(revision, drive.revision());
        assertEquals(1, drive.typeCount());
        assertEquals(Long.MAX_VALUE, drive.totalCount());

        assertEquals(10L, drive.remove(1, 10L));
        assertEquals(Long.MAX_VALUE - 10L, drive.get(1));
        assertEquals(Long.MAX_VALUE - 10L, drive.totalCount());
        assertEquals(10L, drive.add(1, 100L));
        assertEquals(Long.MAX_VALUE, drive.get(1));
        assertEquals(Long.MAX_VALUE, drive.totalCount());
        assertEquals(Long.MAX_VALUE, drive.remove(1, Long.MAX_VALUE));
        assertEquals(0L, drive.get(1));
        assertEquals(0, drive.typeCount());
        assertEquals(0L, drive.totalCount());
        assertFalse(drive.hasType(1));

        DriveLedger fresh = new DriveLedger(id(2));
        assertEquals(Long.MAX_VALUE, fresh.add(0, Long.MAX_VALUE));
        assertEquals(Long.MAX_VALUE, fresh.totalCount());
        assertEquals(Long.MAX_VALUE, fresh.get(0));
        assertEquals(0L, fresh.add(0, 1L));
        assertEquals(0L, fresh.add(3, 1L));
    }

    @Test
    void removeNeverOverExtractsAndDropsEmptiedTypes() {
        DriveLedger drive = new DriveLedger(id(1));
        assertEquals(10L, drive.add(1, 10L));
        assertEquals(3L, drive.add(2, 3L));
        assertEquals(4L, drive.remove(1, 4L));
        assertEquals(6L, drive.get(1));
        assertEquals(9L, drive.totalCount());
        assertEquals(6L, drive.remove(1, 100L));
        assertEquals(0L, drive.get(1));
        assertFalse(drive.hasType(1));
        assertEquals(1, drive.typeCount());
        assertEquals(3L, drive.totalCount());
        long revision = drive.revision();
        assertEquals(0L, drive.remove(1, 1L));
        assertEquals(0L, drive.remove(99, 1L));
        assertEquals(0L, drive.remove(-1, 1L));
        assertEquals(0L, drive.remove(Integer.MIN_VALUE, Long.MAX_VALUE));
        assertEquals(0L, drive.remove(2, 0L));
        assertEquals(0L, drive.remove(2, -5L));
        assertEquals(0L, drive.remove(2, Long.MIN_VALUE));
        assertEquals(revision, drive.revision());
        assertEquals(Map.of(2, 3L), entries(drive));
        assertEquals(3L, drive.remove(2, Long.MAX_VALUE));
        assertEquals(0L, drive.totalCount());
        assertEquals(0, drive.typeCount());
        assertTrue(entries(drive).isEmpty());
        assertTrue(drive.hasFreeTypeSlot());
        assertEquals(StorageLimits.TYPES_PER_DRIVE, drive.freeTypeSlots());
    }

    @Test
    void forEachVisitsEveryTypeOnceWithItsCount() {
        DriveLedger drive = new DriveLedger(id(1));
        Map<Integer, Long> expected = new HashMap<>();
        for (int i = 0; i < 1500; i++) {
            int typeId = i * 2;
            long amount = 1L + (i * 37L) % 1000L;
            assertEquals(amount, drive.add(typeId, amount));
            expected.put(typeId, amount);
            if (i % 3 == 0) {
                long extra = 5L;
                assertEquals(extra, drive.add(typeId, extra));
                expected.put(typeId, amount + extra);
            }
            if (i % 7 == 0) {
                long beforeRemove = amount + (i % 3 == 0 ? 5L : 0L);
                long removed = Math.min(2L, beforeRemove);
                assertEquals(removed, drive.remove(typeId, 2L));
                long left = beforeRemove - removed;
                if (left == 0L) {
                    expected.remove(typeId);
                } else {
                    expected.put(typeId, left);
                }
            }
        }
        Map<Integer, Long> actual = entries(drive);
        assertEquals(expected, actual);
        long sum = 0L;
        for (long value : actual.values()) {
            sum += value;
        }
        assertEquals(sum, drive.totalCount());
        assertEquals(expected.size(), drive.typeCount());
    }

    @Test
    void randomizedOperationsMaintainInvariantsWithFixedSeed() {
        Random random = new Random(0x0D21E1EDL);
        DriveLedger drive = new DriveLedger(id(77));
        Map<Integer, Long> model = new HashMap<>();
        long modelTotal = 0L;
        long modelRevision = 0L;
        for (int step = 0; step < 8000; step++) {
            boolean insert = random.nextInt(100) < 55;
            int typeId;
            int typePick = random.nextInt(20);
            if (typePick == 0) {
                typeId = -1 - random.nextInt(20);
            } else {
                typeId = random.nextInt(2300) - 5;
            }
            long amount;
            int amountPick = random.nextInt(24);
            if (amountPick == 0) {
                amount = Long.MAX_VALUE;
            } else if (amountPick == 1) {
                amount = Long.MAX_VALUE - random.nextInt(10_000);
            } else if (amountPick == 2) {
                amount = 0L;
            } else if (amountPick == 3) {
                amount = -1L - random.nextInt(10_000);
            } else if (amountPick == 4) {
                amount = Long.MIN_VALUE;
            } else {
                amount = 1L + random.nextInt(1_000_000);
            }
            Long before = model.get(typeId);
            long beforeCount = before == null ? 0L : before;
            if (insert) {
                long expected;
                if (typeId < 0 || amount <= 0L) {
                    expected = 0L;
                } else if (beforeCount == 0L && model.size() >= StorageLimits.TYPES_PER_DRIVE) {
                    expected = 0L;
                } else {
                    long room = Long.MAX_VALUE - modelTotal;
                    expected = Math.min(amount, room);
                    if (expected <= 0L) {
                        expected = 0L;
                    }
                }
                long got = drive.add(typeId, amount);
                assertEquals(expected, got, "add result at step " + step);
                if (expected > 0L) {
                    model.put(typeId, beforeCount + expected);
                    modelTotal += expected;
                    modelRevision++;
                }
            } else {
                long expected = 0L;
                if (typeId >= 0 && amount > 0L && beforeCount > 0L) {
                    expected = Math.min(amount, beforeCount);
                }
                long got = drive.remove(typeId, amount);
                assertEquals(expected, got, "remove result at step " + step);
                if (expected > 0L) {
                    long remaining = beforeCount - expected;
                    if (remaining == 0L) {
                        model.remove(typeId);
                    } else {
                        model.put(typeId, remaining);
                    }
                    modelTotal -= expected;
                    modelRevision++;
                }
            }
            assertEquals(modelTotal, drive.totalCount(), "total at step " + step);
            assertEquals(modelRevision, drive.revision(), "revision at step " + step);
            assertEquals(model.size(), drive.typeCount(), "type count at step " + step);
            assertEquals(model.getOrDefault(typeId, 0L).longValue(), drive.get(typeId));
            assertEquals(model.containsKey(typeId), drive.hasType(typeId));
            assertTrue(drive.typeCount() <= StorageLimits.TYPES_PER_DRIVE);
            assertTrue(drive.totalCount() >= 0L);
            assertEquals(StorageLimits.TYPES_PER_DRIVE - model.size(), drive.freeTypeSlots());
            assertEquals(model.size() < StorageLimits.TYPES_PER_DRIVE, drive.hasFreeTypeSlot());
            if (step % 97 == 0) {
                Map<Integer, Long> snapshot = entries(drive);
                assertEquals(model, snapshot);
                long sum = 0L;
                for (long value : snapshot.values()) {
                    sum += value;
                }
                assertEquals(modelTotal, sum);
            }
        }
        assertEquals(model, entries(drive));
    }
}
