package com.superbia.storage.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelLedgerTest {
    private static final long RANDOM_SEED = 0x5B1A2026L;

    private static UUID uuid(int n) {
        return new UUID(0x5B00000000000000L, n);
    }

    private static DriveLedger drive(int id) {
        return new DriveLedger(uuid(id));
    }

    private static DriveLedger driveWith(int id, Object... typeAmountPairs) {
        DriveLedger drive = drive(id);
        assertEquals(0, typeAmountPairs.length % 2);
        for (int i = 0; i < typeAmountPairs.length; i += 2) {
            int typeId = ((Integer) typeAmountPairs[i]).intValue();
            long amount = ((Number) typeAmountPairs[i + 1]).longValue();
            assertEquals(amount, drive.add(typeId, amount), "fixture add failed");
        }
        return drive;
    }

    private static List<DriveLedger> emptyBatch() {
        return new ArrayList<>(Collections.nCopies(ChannelLedger.SLOTS, null));
    }

    /** Full observable state of the ledger and every mounted drive, for zero-side-effect checks. */
    private static String snapshot(ChannelLedger ledger) {
        StringBuilder out = new StringBuilder();
        out.append("rev=").append(ledger.revision())
                .append(" total=").append(ledger.totalCount())
                .append(" types=").append(ledger.typeCount())
                .append(" capacity=").append(ledger.typeCapacity())
                .append(" drives=").append(ledger.driveCount()).append('\n');
        TreeMap<Integer, Long> totals = new TreeMap<>();
        ledger.forEachType(totals::put);
        for (Map.Entry<Integer, Long> e : totals.entrySet()) {
            out.append("type ").append(e.getKey()).append('=').append(e.getValue())
                    .append(" home=").append(ledger.homeSlotOf(e.getKey())).append('\n');
        }
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            DriveLedger drive = ledger.driveAt(slot);
            out.append("slot ").append(slot).append(": ");
            if (drive == null) {
                out.append("empty\n");
                continue;
            }
            out.append(drive.id()).append(" rev=").append(drive.revision())
                    .append(" total=").append(drive.totalCount())
                    .append(" types=").append(drive.typeCount()).append(" {");
            TreeMap<Integer, Long> own = new TreeMap<>();
            drive.forEach(own::put);
            for (Map.Entry<Integer, Long> e : own.entrySet()) {
                out.append(e.getKey()).append('=').append(e.getValue()).append(',');
            }
            out.append("}\n");
        }
        return out.toString();
    }

    /** Checks every capacity, aggregation and home-slot invariant through the public API only. */
    private static void assertInvariants(ChannelLedger ledger) {
        int installed = 0;
        Map<Integer, Long> aggregated = new HashMap<>();
        long summedDriveTotals = 0L;
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            DriveLedger drive = ledger.driveAt(slot);
            if (drive == null) {
                continue;
            }
            installed++;
            assertTrue(drive.typeCount() >= 0 && drive.typeCount() <= StorageLimits.TYPES_PER_DRIVE);
            assertEquals(StorageLimits.TYPES_PER_DRIVE - drive.typeCount(), drive.freeTypeSlots());
            assertEquals(drive.typeCount() < StorageLimits.TYPES_PER_DRIVE, drive.hasFreeTypeSlot());
            Map<Integer, Long> own = new HashMap<>();
            long[] ownSum = {0L};
            drive.forEach((typeId, count) -> {
                assertTrue(typeId >= 0, "drive holds a negative type id");
                assertTrue(count > 0L, "drive holds a non-positive count");
                assertNull(own.put(typeId, count), "drive visited a duplicate type " + typeId);
                ownSum[0] += count;
            });
            assertEquals(drive.typeCount(), own.size());
            assertEquals(drive.totalCount(), ownSum[0]);
            for (Map.Entry<Integer, Long> e : own.entrySet()) {
                long previous = aggregated.getOrDefault(e.getKey(), 0L);
                aggregated.put(e.getKey(), previous + e.getValue());
            }
            summedDriveTotals += drive.totalCount();
        }
        assertEquals(installed, ledger.driveCount());
        assertEquals(installed * StorageLimits.TYPES_PER_DRIVE, ledger.typeCapacity());
        assertTrue(installed >= 0 && installed <= StorageLimits.MAX_DRIVES);

        Map<Integer, Long> totals = new HashMap<>();
        ledger.forEachType((typeId, count) -> {
            assertTrue(typeId >= 0, "ledger holds a negative type id");
            assertTrue(count > 0L, "ledger holds a non-positive total");
            assertNull(totals.put(typeId, count), "ledger visited a duplicate type " + typeId);
        });
        assertEquals(ledger.typeCount(), totals.size());
        assertEquals(aggregated, totals, "totals must equal the sum over mounted drives");
        assertTrue(ledger.typeCount() <= ledger.typeCapacity(), "typeCount must not exceed nominal capacity");

        long summedTotals = 0L;
        for (Map.Entry<Integer, Long> e : totals.entrySet()) {
            int typeId = e.getKey();
            long count = e.getValue();
            assertEquals(count, ledger.getCount(typeId));
            assertTrue(ledger.isTypeKnown(typeId));
            int home = ledger.homeSlotOf(typeId);
            assertTrue(home >= 0 && home < ChannelLedger.SLOTS, "home slot out of range for type " + typeId);
            DriveLedger homeDrive = ledger.driveAt(home);
            assertNotNull(homeDrive, "home slot has no drive for type " + typeId);
            assertTrue(homeDrive.get(typeId) > 0L, "home drive does not hold type " + typeId);
            summedTotals += count;
        }
        for (Integer typeId : aggregated.keySet()) {
            assertTrue(totals.containsKey(typeId), "aggregated type missing from ledger: " + typeId);
        }
        assertEquals(summedDriveTotals, ledger.totalCount(), "totalCount must equal the sum of drive totals");
        assertEquals(summedTotals, ledger.totalCount(), "totalCount must equal the sum of per-type totals");
        assertTrue(ledger.totalCount() >= 0L);
        assertTrue(ledger.totalCount() <= StorageLimits.MAX_TOTAL_COUNT);

        int expectedFirstFree = -1;
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            DriveLedger drive = ledger.driveAt(slot);
            if (drive != null && drive.typeCount() < StorageLimits.TYPES_PER_DRIVE) {
                expectedFirstFree = slot;
                break;
            }
        }
        assertEquals(expectedFirstFree, ledger.firstDriveWithFreeTypeSlot());
        assertEquals(expectedFirstFree >= 0, ledger.hasFreeTypeSlotOnSomeDrive());
        assertEquals(-1, ledger.homeSlotOf(-1));
        assertEquals(-1, ledger.homeSlotOf(Integer.MIN_VALUE));
    }

    @Test
    void constantsMatchSpecification() {
        assertEquals(10, ChannelLedger.SLOTS);
        assertEquals(StorageLimits.MAX_DRIVES, ChannelLedger.SLOTS);
        assertEquals(2048, StorageLimits.TYPES_PER_DRIVE);
        assertEquals(20480, StorageLimits.MAX_TYPES_PER_CHANNEL);
        assertEquals(20480, StorageLimits.TYPES_PER_DRIVE * ChannelLedger.SLOTS);
        assertEquals(Long.MAX_VALUE, StorageLimits.MAX_TOTAL_COUNT);
    }

    @Test
    void emptyChannelHasZeroCapacityAndRejectsOperations() {
        ChannelLedger ledger = new ChannelLedger(7L);
        assertEquals(7L, ledger.revision());
        assertEquals(0L, new ChannelLedger(-3L).revision());
        assertInvariants(ledger);
        assertEquals(0, ledger.driveCount());
        assertEquals(0, ledger.typeCapacity());
        assertEquals(0, ledger.typeCount());
        assertEquals(0L, ledger.totalCount());
        assertEquals(-1, ledger.firstDriveWithFreeTypeSlot());
        assertFalse(ledger.hasFreeTypeSlotOnSomeDrive());
        for (int slot : new int[] {-1, 0, 9, 10, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertNull(ledger.driveAt(slot));
        }
        for (int typeId : new int[] {-1, 0, 1, Integer.MAX_VALUE}) {
            assertEquals(0L, ledger.getCount(typeId));
            assertEquals(-1, ledger.homeSlotOf(typeId));
            assertFalse(ledger.isTypeKnown(typeId));
            assertEquals(0L, ledger.insert(typeId, 10L, true));
            assertEquals(0L, ledger.insert(typeId, 10L, false));
            assertEquals(0L, ledger.extract(typeId, 10L, true));
            assertEquals(0L, ledger.extract(typeId, 10L, false));
        }
        for (int slot : new int[] {-1, 0, 9, 10}) {
            assertNull(ledger.unmount(slot));
        }
        assertEquals(7L, ledger.revision());
        ledger.forEachType((typeId, count) -> {
            throw new AssertionError("empty channel must not report types");
        });
        assertInvariants(ledger);
    }

    @Test
    void mountingDrivesScalesCapacityBy2048() {
        ChannelLedger ledger = new ChannelLedger(0L);
        int[] slots = {3, 7, 1, 9, 5, 0, 8, 2, 6, 4};
        DriveLedger[] drives = new DriveLedger[slots.length];
        for (int n = 0; n < slots.length; n++) {
            assertEquals(n, ledger.driveCount());
            assertEquals(n * 2048, ledger.typeCapacity());
            DriveLedger drive = driveWith(100 + n, n, n + 1L);
            drives[n] = drive;
            assertTrue(ledger.mount(slots[n], drive));
            assertEquals(n + 1L, ledger.revision());
            assertEquals(n + 1, ledger.driveCount());
            assertEquals((n + 1) * 2048, ledger.typeCapacity());
            assertSame(drive, ledger.driveAt(slots[n]));
            assertEquals(n + 1, ledger.typeCount());
            assertInvariants(ledger);
        }
        assertEquals(10, ledger.driveCount());
        assertEquals(20480, ledger.typeCapacity());
        assertEquals(10, ledger.typeCount());
        assertEquals(55L, ledger.totalCount());
        assertEquals(10L, ledger.revision());
        assertEquals(3, ledger.homeSlotOf(0));
        assertEquals(7, ledger.homeSlotOf(1));
        assertEquals(0, ledger.homeSlotOf(5));
        assertEquals(5, ledger.homeSlotOf(4));

        long revision = ledger.revision();
        int remaining = 10;
        for (int slot : new int[] {7, 3, 9, 1, 5, 8, 0, 4, 2, 6}) {
            DriveLedger removed = ledger.unmount(slot);
            assertNotNull(removed);
            assertTrue(Arrays.asList(drives).contains(removed));
            assertNull(ledger.driveAt(slot));
            revision++;
            remaining--;
            assertEquals(revision, ledger.revision());
            assertEquals(remaining, ledger.driveCount());
            assertEquals(remaining * 2048, ledger.typeCapacity());
            assertInvariants(ledger);
        }
        assertEquals(20L, ledger.revision());
        assertEquals(0, ledger.driveCount());
        assertEquals(0, ledger.typeCapacity());
        assertEquals(0, ledger.typeCount());
        assertEquals(0L, ledger.totalCount());
        for (int n = 0; n < drives.length; n++) {
            assertEquals(n + 1L, drives[n].get(n));
            assertEquals(1, drives[n].typeCount());
            assertEquals(n + 1L, drives[n].totalCount());
        }
    }

    @Test
    void newTypesFillFirstDriveWithFreeSlotInOrderUpTo20480() {
        ChannelLedger ledger = new ChannelLedger(0L);
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            assertTrue(ledger.mount(slot, drive(1000 + slot)));
        }
        int maxTypes = StorageLimits.MAX_TYPES_PER_CHANNEL;
        assertEquals(20480, maxTypes);
        long expectedTotal = 0L;
        long[] driveTotals = new long[ChannelLedger.SLOTS];
        for (int typeId = 0; typeId < maxTypes; typeId++) {
            long amount = (typeId % 97) + 1L;
            int expectedHome = typeId / StorageLimits.TYPES_PER_DRIVE;
            assertEquals(amount, ledger.insert(typeId, amount, false));
            assertEquals(expectedHome, ledger.homeSlotOf(typeId));
            assertEquals(amount, ledger.driveAt(expectedHome).get(typeId));
            expectedTotal += amount;
            driveTotals[expectedHome] += amount;
        }
        assertEquals(maxTypes, ledger.typeCount());
        assertEquals(maxTypes, ledger.typeCapacity());
        assertEquals(expectedTotal, ledger.totalCount());
        assertEquals(10L + maxTypes, ledger.revision());
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            DriveLedger drive = ledger.driveAt(slot);
            assertEquals(2048, drive.typeCount());
            assertEquals(0, drive.freeTypeSlots());
            assertFalse(drive.hasFreeTypeSlot());
            assertEquals(driveTotals[slot], drive.totalCount());
            assertTrue(driveTotals[slot] > 0L);
        }
        assertEquals(-1, ledger.firstDriveWithFreeTypeSlot());
        assertFalse(ledger.hasFreeTypeSlotOnSomeDrive());
        assertInvariants(ledger);

        String before = snapshot(ledger);
        long revisionBefore = ledger.revision();
        assertEquals(0L, ledger.insert(maxTypes, 1L, true));
        assertEquals(0L, ledger.insert(maxTypes, 1L, false));
        assertEquals(0L, ledger.insert(maxTypes + 12345, Long.MAX_VALUE, false));
        assertEquals(0L, ledger.insert(maxTypes, Long.MAX_VALUE, true));
        assertEquals(revisionBefore, ledger.revision());
        assertEquals(before, snapshot(ledger));

        long total = expectedTotal;
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            int typeId = slot * StorageLimits.TYPES_PER_DRIVE + (slot * 137) % StorageLimits.TYPES_PER_DRIVE;
            long countBefore = ledger.getCount(typeId);
            long driveBefore = ledger.driveAt(slot).get(typeId);
            assertEquals(5L, ledger.insert(typeId, 5L, false));
            assertEquals(countBefore + 5L, ledger.getCount(typeId));
            assertEquals(driveBefore + 5L, ledger.driveAt(slot).get(typeId));
            total += 5L;
            revisionBefore++;
            assertEquals(revisionBefore, ledger.revision());
        }
        assertEquals(total, ledger.totalCount());
        assertEquals(20480, ledger.typeCount());
        assertEquals(maxTypes, ledger.typeCapacity());
        assertInvariants(ledger);
    }

    @Test
    void fullDrivesAreSkippedAndExistingTypesGrowOnlyOnHome() {
        DriveLedger full = drive(1);
        for (int typeId = 0; typeId < StorageLimits.TYPES_PER_DRIVE; typeId++) {
            assertEquals(1L, full.add(10000 + typeId, 1L));
        }
        assertFalse(full.hasFreeTypeSlot());
        assertEquals(0, full.freeTypeSlots());
        DriveLedger partial = driveWith(2, 5, 3L);
        DriveLedger empty = drive(3);
        ChannelLedger ledger = new ChannelLedger(0L);
        assertTrue(ledger.mount(0, full));
        assertTrue(ledger.mount(1, partial));
        assertTrue(ledger.mount(2, empty));
        assertEquals(1, ledger.firstDriveWithFreeTypeSlot());
        assertTrue(ledger.hasFreeTypeSlotOnSomeDrive());
        assertEquals(3 * 2048, ledger.typeCapacity());
        assertEquals(2049, ledger.typeCount());
        assertInvariants(ledger);

        // Existing type grows on its home drive (slot 1); the empty slot 2 and full slot 0 are untouched.
        assertEquals(4L, ledger.insert(5, 4L, false));
        assertEquals(7L, partial.get(5));
        assertEquals(0L, full.get(5));
        assertEquals(0, empty.typeCount());
        assertEquals(0L, ledger.driveAt(2).totalCount());

        // A new type also prefers slot 1 because it is the first drive with a free type slot.
        assertEquals(2L, ledger.insert(6, 2L, false));
        assertEquals(1, ledger.homeSlotOf(6));
        assertEquals(2L, partial.get(6));
        assertEquals(0L, empty.get(6));

        for (int typeId = 100; partial.hasFreeTypeSlot(); typeId++) {
            assertEquals(1L, ledger.insert(typeId, 1L, false));
            assertEquals(1, ledger.homeSlotOf(typeId));
            assertEquals(1L, partial.get(typeId));
        }
        assertEquals(2048, partial.typeCount());
        assertEquals(0, partial.freeTypeSlots());
        assertEquals(2, ledger.firstDriveWithFreeTypeSlot());
        assertEquals(4096, ledger.typeCount());

        int nextNewType = 50000;
        assertEquals(1L, ledger.insert(nextNewType, 1L, false));
        assertEquals(2, ledger.homeSlotOf(nextNewType));
        assertEquals(1L, empty.get(nextNewType));
        assertEquals(1, empty.typeCount());

        // The full drive in slot 0 still accepts growth of a type it already holds.
        assertEquals(9L, ledger.insert(10000, 9L, false));
        assertEquals(10L, full.get(10000));
        assertEquals(0, ledger.homeSlotOf(10000));
        assertInvariants(ledger);
    }

    @Test
    void overlappingDrivesRejectNewTypesEvenBelowNominalCapacity() {
        ChannelLedger ledger = new ChannelLedger(0L);
        for (int slot = 0; slot < ChannelLedger.SLOTS; slot++) {
            DriveLedger drive = drive(10 + slot);
            for (int typeId = 0; typeId < StorageLimits.TYPES_PER_DRIVE; typeId++) {
                assertEquals(1L, drive.add(typeId, 1L));
            }
            assertTrue(ledger.mount(slot, drive));
        }
        assertEquals(2048, ledger.typeCount());
        assertEquals(20480, ledger.typeCapacity());
        assertEquals(20480, ledger.totalCount());
        assertTrue(ledger.typeCount() < ledger.typeCapacity());
        assertEquals(-1, ledger.firstDriveWithFreeTypeSlot());
        assertFalse(ledger.hasFreeTypeSlotOnSomeDrive());
        for (int typeId = 0; typeId < StorageLimits.TYPES_PER_DRIVE; typeId++) {
            assertEquals(10L, ledger.getCount(typeId));
            assertEquals(0, ledger.homeSlotOf(typeId));
        }
        assertInvariants(ledger);

        long revision = ledger.revision();
        String before = snapshot(ledger);
        assertEquals(0L, ledger.insert(2048, 1L, true));
        assertEquals(0L, ledger.insert(2048, 1L, false));
        assertEquals(0L, ledger.insert(99999, Long.MAX_VALUE, false));
        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));

        // Existing types keep growing on their home drive.
        assertEquals(7L, ledger.insert(0, 7L, false));
        assertEquals(17L, ledger.getCount(0));
        assertEquals(8L, ledger.driveAt(0).get(0));
        assertEquals(1L, ledger.driveAt(1).get(0));

        // Removing one overlapping drive still leaves every installed drive full.
        DriveLedger removed = ledger.unmount(4);
        assertNotNull(removed);
        assertEquals(2048, removed.typeCount());
        assertEquals(2048L, removed.totalCount());
        assertEquals(1L, removed.get(0));
        assertEquals(0L, removed.get(2048));
        assertEquals(9 * 2048, ledger.typeCapacity());
        assertEquals(2048, ledger.typeCount());
        assertTrue(ledger.typeCount() < ledger.typeCapacity());
        assertEquals(-1, ledger.firstDriveWithFreeTypeSlot());
        assertEquals(0L, ledger.insert(2048, 1L, false));
        assertEquals(16L, ledger.getCount(0));
        assertEquals(9L, ledger.getCount(1));
        assertInvariants(ledger);

        // Installing a fresh drive finally provides a real free type slot.
        DriveLedger fresh = drive(777);
        assertTrue(ledger.mount(4, fresh));
        assertEquals(4, ledger.firstDriveWithFreeTypeSlot());
        assertEquals(3L, ledger.insert(2048, 3L, false));
        assertEquals(4, ledger.homeSlotOf(2048));
        assertEquals(3L, fresh.get(2048));
        assertEquals(3L, ledger.getCount(2048));
        assertEquals(2L, ledger.insert(2048, 2L, false));
        assertEquals(5L, fresh.get(2048));
        assertEquals(4, ledger.homeSlotOf(2048));
        assertInvariants(ledger);
    }

    @Test
    void longSaturationAcceptsPartialAndNeverOverflows() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger drive = drive(1);
        assertTrue(ledger.mount(0, drive));
        long near = Long.MAX_VALUE - 10L;
        assertEquals(near, ledger.insert(0, near, false));
        assertEquals(near, ledger.getCount(0));
        assertEquals(near, drive.get(0));
        assertEquals(near, ledger.totalCount());
        long revision = ledger.revision();
        String before = snapshot(ledger);

        assertEquals(10L, ledger.insert(0, 100L, true));
        assertEquals(before, snapshot(ledger));
        assertEquals(revision, ledger.revision());
        assertEquals(10L, ledger.insert(0, 100L, false));
        revision++;
        assertEquals(Long.MAX_VALUE, ledger.getCount(0));
        assertEquals(Long.MAX_VALUE, drive.get(0));
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(Long.MAX_VALUE, drive.totalCount());
        assertEquals(revision, ledger.revision());
        assertEquals(1, ledger.typeCount());
        assertEquals(2048, ledger.typeCapacity());
        assertInvariants(ledger);

        String full = snapshot(ledger);
        assertEquals(0L, ledger.insert(0, 1L, true));
        assertEquals(0L, ledger.insert(0, 1L, false));
        assertEquals(0L, ledger.insert(1, Long.MAX_VALUE, true));
        assertEquals(0L, ledger.insert(1, 1L, false));
        assertEquals(0L, ledger.insert(2048, 1L, false));
        assertEquals(revision, ledger.revision());
        assertEquals(full, snapshot(ledger));
        assertFalse(ledger.isTypeKnown(1));
        assertEquals(-1, ledger.homeSlotOf(1));

        assertEquals(5L, ledger.extract(0, 5L, true));
        assertEquals(full, snapshot(ledger));
        assertEquals(revision, ledger.revision());
        assertEquals(5L, ledger.extract(0, 5L, false));
        revision++;
        assertEquals(Long.MAX_VALUE - 5L, ledger.getCount(0));
        assertEquals(Long.MAX_VALUE - 5L, drive.get(0));
        assertEquals(Long.MAX_VALUE - 5L, ledger.totalCount());
        assertEquals(revision, ledger.revision());
        assertEquals(5L, ledger.insert(0, 10L, true));
        assertEquals(5L, ledger.insert(0, 10L, false));
        revision++;
        assertEquals(Long.MAX_VALUE, ledger.getCount(0));
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(revision, ledger.revision());

        // A new type is rejected while the channel total is saturated and is not registered.
        assertEquals(0L, ledger.insert(7, 1L, true));
        assertEquals(0L, ledger.insert(7, 1L, false));
        assertFalse(ledger.isTypeKnown(7));
        assertEquals(-1, ledger.homeSlotOf(7));
        assertEquals(1, ledger.typeCount());
        assertEquals(revision, ledger.revision());
        assertInvariants(ledger);

        // Draining everything removes the type and frees the total budget for new types.
        assertEquals(Long.MAX_VALUE, ledger.extract(0, Long.MAX_VALUE, false));
        revision++;
        assertEquals(0L, ledger.totalCount());
        assertEquals(0L, drive.totalCount());
        assertEquals(0, ledger.typeCount());
        assertEquals(0, drive.typeCount());
        assertEquals(-1, ledger.homeSlotOf(0));
        assertEquals(revision, ledger.revision());
        assertEquals(0L, ledger.extract(0, 1L, false));
        assertEquals(revision, ledger.revision());
        assertEquals(Long.MAX_VALUE, ledger.insert(7, Long.MAX_VALUE, false));
        revision++;
        assertEquals(0, ledger.homeSlotOf(7));
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(revision, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void newTypeInsertionCanBePartiallyAccepted() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger drive = drive(1);
        assertTrue(ledger.mount(0, drive));
        long near = Long.MAX_VALUE - 4L;
        assertEquals(near, ledger.insert(0, near, false));
        assertEquals(0, ledger.homeSlotOf(0));
        assertEquals(1, ledger.typeCount());
        long revision = ledger.revision();
        String before = snapshot(ledger);

        assertEquals(4L, ledger.insert(1, 100L, true));
        assertEquals(before, snapshot(ledger));
        assertEquals(revision, ledger.revision());
        assertEquals(4L, ledger.insert(1, 100L, false));
        revision++;
        assertEquals(4L, drive.get(1));
        assertEquals(4L, ledger.getCount(1));
        assertEquals(near, drive.get(0));
        assertEquals(near, ledger.getCount(0));
        assertEquals(0, ledger.homeSlotOf(1));
        assertEquals(2, ledger.typeCount());
        assertEquals(2, drive.typeCount());
        assertEquals(Long.MAX_VALUE, drive.totalCount());
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(revision, ledger.revision());
        assertEquals(0L, ledger.insert(1, 1L, false));
        assertEquals(0L, ledger.insert(2, 1L, false));
        assertEquals(revision, ledger.revision());
        assertInvariants(ledger);

        assertEquals(1L, ledger.extract(1, 1L, false));
        revision++;
        assertEquals(3L, drive.get(1));
        assertEquals(3L, ledger.getCount(1));
        assertEquals(Long.MAX_VALUE - 1L, ledger.totalCount());
        assertEquals(1L, ledger.insert(1, 5L, true));
        assertEquals(1L, ledger.insert(1, 5L, false));
        revision++;
        assertEquals(4L, drive.get(1));
        assertEquals(4L, ledger.getCount(1));
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(0L, ledger.insert(1, 1L, false));
        assertEquals(revision, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void simulateIsSideEffectFreeAndMatchesExecute() {
        ChannelLedger ledger = new ChannelLedger(3L);
        DriveLedger d2 = driveWith(3, 5, 7L, 7, 1L);
        DriveLedger d0 = driveWith(1, 5, 2L);
        DriveLedger d1 = driveWith(2, 5, 9L, 6, 4L);
        assertTrue(ledger.mount(2, d2));
        assertTrue(ledger.mount(0, d0));
        assertTrue(ledger.mount(1, d1));
        assertEquals(6L, ledger.revision());
        assertEquals(2, ledger.homeSlotOf(5));
        assertEquals(1, ledger.homeSlotOf(6));
        assertEquals(2, ledger.homeSlotOf(7));
        assertEquals(18L, ledger.getCount(5));
        assertEquals(4L, ledger.getCount(6));
        assertEquals(1L, ledger.getCount(7));
        assertEquals(23L, ledger.totalCount());
        assertEquals(3, ledger.typeCount());
        assertInvariants(ledger);

        String s0 = snapshot(ledger);
        assertEquals(11L, ledger.insert(5, 11L, true));
        assertEquals(s0, snapshot(ledger));
        assertEquals(6L, ledger.revision());
        assertEquals(11L, ledger.insert(5, 11L, false));
        assertEquals(7L, ledger.revision());
        assertEquals(18L, d2.get(5));
        assertEquals(19L, d2.totalCount());
        assertEquals(29L, ledger.getCount(5));
        assertEquals(34L, ledger.totalCount());
        assertEquals(9L, d1.get(5));
        assertEquals(2L, d0.get(5));

        String s1 = snapshot(ledger);
        assertEquals(6L, ledger.insert(8, 6L, true));
        assertEquals(s1, snapshot(ledger));
        assertEquals(7L, ledger.revision());
        assertEquals(6L, ledger.insert(8, 6L, false));
        assertEquals(8L, ledger.revision());
        assertEquals(0, ledger.homeSlotOf(8));
        assertEquals(6L, d0.get(8));
        assertEquals(0L, d1.get(8));
        assertEquals(6L, ledger.getCount(8));
        assertEquals(4, ledger.typeCount());
        assertEquals(40L, ledger.totalCount());

        String s2 = snapshot(ledger);
        assertEquals(3L, ledger.insert(6, 3L, true));
        assertEquals(s2, snapshot(ledger));
        assertEquals(8L, ledger.revision());
        assertEquals(3L, ledger.insert(6, 3L, false));
        assertEquals(9L, ledger.revision());
        assertEquals(1, ledger.homeSlotOf(6));
        assertEquals(7L, d1.get(6));
        assertEquals(7L, ledger.getCount(6));
        assertEquals(43L, ledger.totalCount());

        String s3 = snapshot(ledger);
        assertEquals(10L, ledger.extract(5, 10L, true));
        assertEquals(s3, snapshot(ledger));
        assertEquals(9L, ledger.revision());
        assertEquals(10L, ledger.extract(5, 10L, false));
        assertEquals(10L, ledger.revision());
        assertEquals(8L, d2.get(5));
        assertEquals(19L, ledger.getCount(5));
        assertEquals(33L, ledger.totalCount());
        assertEquals(2, ledger.homeSlotOf(5));
        assertEquals(2L, d0.get(5));
        assertEquals(9L, d1.get(5));

        String s4 = snapshot(ledger);
        assertEquals(19L, ledger.extract(5, 1000L, true));
        assertEquals(s4, snapshot(ledger));
        assertEquals(10L, ledger.revision());
        assertEquals(19L, ledger.extract(5, 1000L, false));
        assertEquals(11L, ledger.revision());
        assertEquals(0L, d2.get(5));
        assertEquals(0L, d0.get(5));
        assertEquals(0L, d1.get(5));
        assertFalse(ledger.isTypeKnown(5));
        assertEquals(-1, ledger.homeSlotOf(5));
        assertEquals(3, ledger.typeCount());
        assertEquals(14L, ledger.totalCount());
        assertEquals(7L, ledger.getCount(6));
        assertEquals(1L, ledger.getCount(7));
        assertEquals(6L, ledger.getCount(8));

        String s5 = snapshot(ledger);
        assertEquals(0L, ledger.extract(999, 5L, true));
        assertEquals(0L, ledger.extract(999, 5L, false));
        assertEquals(0L, ledger.extract(5, 5L, true));
        assertEquals(0L, ledger.extract(5, 5L, false));
        assertEquals(0L, ledger.extract(-1, 5L, true));
        assertEquals(0L, ledger.extract(8, 0L, false));
        assertEquals(0L, ledger.extract(8, -2L, false));
        assertEquals(0L, ledger.insert(-1, 5L, true));
        assertEquals(0L, ledger.insert(-1, 5L, false));
        assertEquals(0L, ledger.insert(8, 0L, true));
        assertEquals(0L, ledger.insert(8, -3L, false));
        assertEquals(0L, ledger.insert(8, 0L, false));
        assertEquals(0L, ledger.insert(8, Long.MIN_VALUE, false));
        assertEquals(s5, snapshot(ledger));
        assertEquals(11L, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void homeIsPreferredAndPartiallyDrainedHomeStays() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger slot2 = driveWith(3, 7, 11L);
        DriveLedger slot0 = driveWith(1, 7, 5L);
        DriveLedger slot1 = driveWith(2, 7, 9L);
        assertTrue(ledger.mount(2, slot2));
        assertTrue(ledger.mount(0, slot0));
        assertTrue(ledger.mount(1, slot1));
        assertEquals(2, ledger.homeSlotOf(7));
        assertEquals(25L, ledger.getCount(7));
        assertEquals(25L, ledger.totalCount());
        assertInvariants(ledger);

        assertEquals(4L, ledger.extract(7, 4L, false));
        assertEquals(7L, slot2.get(7));
        assertEquals(5L, slot0.get(7));
        assertEquals(9L, slot1.get(7));
        assertEquals(21L, ledger.getCount(7));
        assertEquals(21L, ledger.totalCount());
        assertEquals(2, ledger.homeSlotOf(7));
        assertEquals(4L, ledger.revision());
        assertInvariants(ledger);

        // Home (slot 2) has 7; the next 5 come from slot 0; slot 1 is untouched and becomes home.
        assertEquals(12L, ledger.extract(7, 12L, false));
        assertEquals(0L, slot2.get(7));
        assertEquals(0L, slot0.get(7));
        assertEquals(9L, slot1.get(7));
        assertEquals(9L, ledger.getCount(7));
        assertEquals(9L, ledger.totalCount());
        assertEquals(1, ledger.homeSlotOf(7));
        assertEquals(5L, ledger.revision());
        assertInvariants(ledger);

        assertEquals(3L, ledger.insert(7, 3L, false));
        assertEquals(12L, slot1.get(7));
        assertEquals(0L, slot2.get(7));
        assertEquals(0L, slot0.get(7));
        assertEquals(1, ledger.homeSlotOf(7));
        assertEquals(12L, ledger.getCount(7));
        assertEquals(12L, ledger.totalCount());
        assertEquals(6L, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void homeDrainsBeforeLowerSlotsThenRemainingDrainAscending() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger slot7 = driveWith(707, 7, 4L);
        DriveLedger slot2 = driveWith(702, 7, 3L);
        DriveLedger slot5 = driveWith(705, 7, 2L);
        DriveLedger slot9 = driveWith(709, 7, 6L);
        // The highest slot is mounted first, so it becomes home even though lower slots also hold the type.
        assertTrue(ledger.mount(7, slot7));
        assertTrue(ledger.mount(2, slot2));
        assertTrue(ledger.mount(5, slot5));
        assertTrue(ledger.mount(9, slot9));
        assertEquals(7, ledger.homeSlotOf(7));
        assertEquals(15L, ledger.getCount(7));
        assertEquals(15L, ledger.totalCount());
        assertEquals(4, ledger.revision());
        assertInvariants(ledger);

        // Home slot 7 (4) is drained first, then the lowest remaining holder slot 2 (2 of 3).
        assertEquals(6L, ledger.extract(7, 6L, false));
        assertEquals(0L, slot7.get(7));
        assertEquals(1L, slot2.get(7));
        assertEquals(2L, slot5.get(7));
        assertEquals(6L, slot9.get(7));
        assertEquals(9L, ledger.getCount(7));
        assertEquals(9L, ledger.totalCount());
        assertEquals(2, ledger.homeSlotOf(7));
        assertEquals(5L, ledger.revision());
        assertInvariants(ledger);

        // New home slot 2 (1), then ascending: slot 5 (2), then slot 9 (1 of 6).
        assertEquals(4L, ledger.extract(7, 4L, false));
        assertEquals(0L, slot2.get(7));
        assertEquals(0L, slot5.get(7));
        assertEquals(0L, slot7.get(7));
        assertEquals(5L, slot9.get(7));
        assertEquals(5L, ledger.getCount(7));
        assertEquals(5L, ledger.totalCount());
        assertEquals(9, ledger.homeSlotOf(7));
        assertEquals(6L, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void homePromotionFollowsUnmountRemountAndSharedMounts() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger slot3 = driveWith(3, 9, 4L);
        DriveLedger slot1 = driveWith(1, 9, 6L);
        DriveLedger slot6 = driveWith(6, 9, 2L);
        assertTrue(ledger.mount(3, slot3));
        assertTrue(ledger.mount(1, slot1));
        assertTrue(ledger.mount(6, slot6));
        assertEquals(3, ledger.homeSlotOf(9));
        assertEquals(12L, ledger.getCount(9));
        assertEquals(12L, ledger.totalCount());
        assertEquals(3, ledger.revision());
        assertInvariants(ledger);

        DriveLedger returned = ledger.unmount(3);
        assertSame(slot3, returned);
        assertEquals(1, ledger.homeSlotOf(9));
        assertEquals(8L, ledger.getCount(9));
        assertEquals(8L, ledger.totalCount());
        assertEquals(2, ledger.driveCount());
        assertEquals(1, ledger.typeCount());
        assertEquals(4L, ledger.revision());
        // The unmounted drive keeps its own content and revision.
        assertEquals(4L, slot3.get(9));
        assertEquals(1, slot3.typeCount());
        assertEquals(4L, slot3.totalCount());
        assertEquals(1L, slot3.revision());
        assertInvariants(ledger);

        // Remounting the returned drive at another slot restores aggregation without stealing home.
        assertTrue(ledger.mount(5, slot3));
        assertEquals(1, ledger.homeSlotOf(9));
        assertEquals(12L, ledger.getCount(9));
        assertEquals(12L, ledger.totalCount());
        assertEquals(3, ledger.driveCount());
        assertEquals(5L, ledger.revision());
        assertInvariants(ledger);

        // A fresh drive holding the same type at a lower slot does not steal home either.
        DriveLedger slot0 = driveWith(0, 9, 100L);
        assertTrue(ledger.mount(0, slot0));
        assertEquals(1, ledger.homeSlotOf(9));
        assertEquals(112L, ledger.getCount(9));
        assertEquals(112L, ledger.totalCount());
        assertEquals(6L, ledger.revision());
        assertEquals(5L, ledger.insert(9, 5L, false));
        assertEquals(11L, slot1.get(9));
        assertEquals(100L, slot0.get(9));
        assertEquals(4L, slot3.get(9));
        assertEquals(2L, slot6.get(9));
        assertEquals(117L, ledger.getCount(9));
        assertEquals(117L, ledger.totalCount());
        assertEquals(1, ledger.homeSlotOf(9));
        assertInvariants(ledger);

        // Unmounting home (slot 1) promotes the lowest remaining holder, slot 0.
        DriveLedger removedHome = ledger.unmount(1);
        assertSame(slot1, removedHome);
        assertEquals(0, ledger.homeSlotOf(9));
        assertEquals(106L, ledger.getCount(9));
        assertEquals(106L, ledger.totalCount());
        assertEquals(3, ledger.driveCount());
        assertInvariants(ledger);
        assertEquals(11L, slot1.get(9));
        assertEquals(1, slot1.typeCount());

        // Draining home slot 0 promotes the lowest other holder, slot 5.
        assertEquals(100L, ledger.extract(9, 100L, false));
        assertEquals(0L, slot0.get(9));
        assertEquals(4L, slot3.get(9));
        assertEquals(2L, slot6.get(9));
        assertEquals(6L, ledger.getCount(9));
        assertEquals(6L, ledger.totalCount());
        assertEquals(5, ledger.homeSlotOf(9));
        assertInvariants(ledger);

        // Unmounting a non-home drive leaves home and the remaining aggregate intact.
        DriveLedger removedNonHome = ledger.unmount(6);
        assertSame(slot6, removedNonHome);
        assertEquals(5, ledger.homeSlotOf(9));
        assertEquals(4L, ledger.getCount(9));
        assertEquals(4L, ledger.totalCount());
        assertEquals(2L, slot6.get(9));
        assertInvariants(ledger);

        // Unmounting the last holder removes the type and its home entry.
        DriveLedger last = ledger.unmount(5);
        assertSame(slot3, last);
        assertEquals(-1, ledger.homeSlotOf(9));
        assertEquals(0L, ledger.getCount(9));
        assertFalse(ledger.isTypeKnown(9));
        assertEquals(0, ledger.typeCount());
        assertEquals(0L, ledger.totalCount());
        assertEquals(1, ledger.driveCount());
        assertSame(slot0, ledger.driveAt(0));
        assertEquals(0, slot0.typeCount());
        assertEquals(4L, slot3.get(9));
        assertInvariants(ledger);
    }

    @Test
    void mountRejectsInvalidAndDuplicateDrivesAtomically() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger resident = driveWith(1, 0, 10L);
        assertTrue(ledger.mount(0, resident));
        DriveLedger sameUuid = new DriveLedger(resident.id());
        assertEquals(3L, sameUuid.add(0, 3L));
        DriveLedger other = driveWith(3, 0, 4L);
        long revision = ledger.revision();
        String before = snapshot(ledger);

        assertFalse(ledger.mount(0, other));
        assertFalse(ledger.mount(0, sameUuid));
        assertFalse(ledger.mount(0, resident));
        assertFalse(ledger.mount(1, sameUuid));
        assertFalse(ledger.mount(1, resident));
        assertFalse(ledger.mount(-1, other));
        assertFalse(ledger.mount(10, other));
        assertFalse(ledger.mount(Integer.MIN_VALUE, other));
        assertFalse(ledger.mount(Integer.MAX_VALUE, other));
        assertFalse(ledger.mount(5, null));
        assertFalse(ledger.mount(0, null));
        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));
        assertNull(ledger.driveAt(1));
        assertEquals(10L, resident.get(0));
        assertEquals(3L, sameUuid.get(0));
        assertEquals(3L, sameUuid.totalCount());
        assertInvariants(ledger);

        assertTrue(ledger.mount(1, other));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(14L, ledger.getCount(0));
        assertEquals(0, ledger.homeSlotOf(0));
        assertEquals(4L, ledger.driveAt(1).get(0));
        assertEquals(10L, resident.get(0));
        assertInvariants(ledger);
    }

    @Test
    void mountRejectsOverflowAtomicallyAndAcceptsExactBoundary() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger first = driveWith(1, 0, 10L);
        assertTrue(ledger.mount(0, first));
        DriveLedger tooLarge = drive(2);
        assertEquals(Long.MAX_VALUE - 5L, tooLarge.add(0, Long.MAX_VALUE - 5L));
        long revision = ledger.revision();
        String before = snapshot(ledger);

        assertFalse(ledger.mount(1, tooLarge));
        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));
        assertNull(ledger.driveAt(1));
        assertEquals(10L, ledger.getCount(0));
        assertEquals(10L, ledger.totalCount());
        assertEquals(1, ledger.driveCount());
        assertEquals(Long.MAX_VALUE - 5L, tooLarge.get(0));
        assertEquals(Long.MAX_VALUE - 5L, tooLarge.totalCount());
        assertInvariants(ledger);

        // channel total 10 + drive total (Long.MAX_VALUE - 10) == Long.MAX_VALUE is accepted.
        DriveLedger exact = drive(3);
        assertEquals(Long.MAX_VALUE - 10L, exact.add(1, Long.MAX_VALUE - 10L));
        assertTrue(ledger.mount(1, exact));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(10L, ledger.getCount(0));
        assertEquals(Long.MAX_VALUE - 10L, ledger.getCount(1));
        assertEquals(1, ledger.homeSlotOf(1));
        assertInvariants(ledger);

        String full = snapshot(ledger);
        assertFalse(ledger.mount(2, driveWith(4, 0, 1L)));
        assertFalse(ledger.mount(2, driveWith(5, 9, 1L)));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(full, snapshot(ledger));
        assertEquals(0L, ledger.insert(1, 1L, false));
        assertEquals(0L, ledger.insert(0, 1L, false));
        assertInvariants(ledger);
    }

    @Test
    void batchDiagnosisReportsEachFailureReason() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger resident = driveWith(10, 1, 3L);
        assertTrue(ledger.mount(2, resident));
        DriveLedger fresh = driveWith(11,2,5L);
        long revision = ledger.revision();
        String before = snapshot(ledger);

        assertFalse(ledger.canMountAll(null));
        assertFalse(ledger.mountAll(null));
        assertEquals(StorageFeedback.INVALID_REQUEST, ledger.diagnoseMountAll(null));
        List<DriveLedger> oversize = new ArrayList<>(Collections.nCopies(ChannelLedger.SLOTS + 1, null));
        assertEquals(StorageFeedback.INVALID_REQUEST, ledger.diagnoseMountAll(oversize));
        assertFalse(ledger.canMountAll(oversize));
        assertFalse(ledger.mountAll(oversize));

        List<DriveLedger> occupied = emptyBatch();
        occupied.set(2, fresh);
        assertEquals(StorageFeedback.DRIVE_OCCUPIED, ledger.diagnoseMountAll(occupied));
        assertFalse(ledger.canMountAll(occupied));
        assertFalse(ledger.mountAll(occupied));

        // An occupied slot is reported before a duplicate-UUID conflict at the same slot.
        List<DriveLedger> occupiedDuplicate = emptyBatch();
        occupiedDuplicate.set(2, new DriveLedger(resident.id()));
        assertEquals(StorageFeedback.DRIVE_OCCUPIED, ledger.diagnoseMountAll(occupiedDuplicate));
        assertFalse(ledger.mountAll(occupiedDuplicate));

        List<DriveLedger> duplicateOfMounted = emptyBatch();
        duplicateOfMounted.set(4, new DriveLedger(resident.id()));
        assertEquals(StorageFeedback.DRIVE_DUPLICATE, ledger.diagnoseMountAll(duplicateOfMounted));
        assertFalse(ledger.canMountAll(duplicateOfMounted));
        assertFalse(ledger.mountAll(duplicateOfMounted));

        DriveLedger copy = driveWith(12, 7, 1L);
        List<DriveLedger> duplicateInBatch = emptyBatch();
        duplicateInBatch.set(0, copy);
        duplicateInBatch.set(5, new DriveLedger(copy.id()));
        assertEquals(StorageFeedback.DRIVE_DUPLICATE, ledger.diagnoseMountAll(duplicateInBatch));
        assertFalse(ledger.canMountAll(duplicateInBatch));
        assertFalse(ledger.mountAll(duplicateInBatch));

        List<DriveLedger> sameObjectTwice = emptyBatch();
        sameObjectTwice.set(1, fresh);
        sameObjectTwice.set(3, fresh);
        assertEquals(StorageFeedback.DRIVE_DUPLICATE, ledger.diagnoseMountAll(sameObjectTwice));
        assertFalse(ledger.mountAll(sameObjectTwice));

        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));
        assertNull(ledger.driveAt(0));
        assertNull(ledger.driveAt(1));
        assertNull(ledger.driveAt(3));
        assertNull(ledger.driveAt(4));
        assertNull(ledger.driveAt(5));
        assertInvariants(ledger);

        assertTrue(ledger.mount(0, fresh));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(5L, ledger.getCount(2));
        assertEquals(0, ledger.homeSlotOf(2));
        assertEquals(3L, ledger.getCount(1));
        assertEquals(2, ledger.homeSlotOf(1));
        assertInvariants(ledger);
    }

    @Test
    void batchOverflowBoundaryAndRejectionAreAtomic() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger big = driveWith(20, 1, Long.MAX_VALUE - 10L);
        assertTrue(ledger.mount(0, big));
        long revision = ledger.revision();
        String before = snapshot(ledger);

        DriveLedger lone = driveWith(24, 5, 11L);
        List<DriveLedger> loneBatch = emptyBatch();
        loneBatch.set(5, lone);
        assertEquals(StorageFeedback.CAPACITY_OVERFLOW, ledger.diagnoseMountAll(loneBatch));
        assertFalse(ledger.canMountAll(loneBatch));
        assertFalse(ledger.mountAll(loneBatch));

        DriveLedger small = driveWith(21, 2, 4L);
        DriveLedger mid = driveWith(22, 3, 6L);
        DriveLedger over = driveWith(23, 4, 1L);
        List<DriveLedger> batch = emptyBatch();
        batch.set(1, small);
        batch.set(2, mid);
        batch.set(3, over);
        assertEquals(StorageFeedback.CAPACITY_OVERFLOW, ledger.diagnoseMountAll(batch));
        assertFalse(ledger.canMountAll(batch));
        assertFalse(ledger.mountAll(batch));
        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));
        assertNull(ledger.driveAt(1));
        assertNull(ledger.driveAt(2));
        assertNull(ledger.driveAt(3));
        assertEquals(4L, small.totalCount());
        assertEquals(6L, mid.totalCount());
        assertEquals(1L, over.totalCount());
        assertInvariants(ledger);

        // Removing the overflowing drive leaves a batch whose sum reaches Long.MAX_VALUE exactly.
        batch.set(3, null);
        assertEquals(StorageFeedback.OK, ledger.diagnoseMountAll(batch));
        assertTrue(ledger.canMountAll(batch));
        assertEquals(revision, ledger.revision());
        assertEquals(before, snapshot(ledger));
        assertTrue(ledger.mountAll(batch));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(Long.MAX_VALUE - 10L, ledger.getCount(1));
        assertEquals(4L, ledger.getCount(2));
        assertEquals(6L, ledger.getCount(3));
        assertEquals(0, ledger.homeSlotOf(1));
        assertEquals(1, ledger.homeSlotOf(2));
        assertEquals(2, ledger.homeSlotOf(3));
        assertNull(ledger.driveAt(3));
        assertEquals(1, over.totalCount());
        assertInvariants(ledger);
    }

    @Test
    void batchMountIsAllOrNothingAndAdvancesRevisionOnce() {
        ChannelLedger ledger = new ChannelLedger(5L);
        assertEquals(5L, ledger.revision());
        DriveLedger a = driveWith(1, 10, 2L, 11, 3L);
        DriveLedger b = driveWith(2, 10, 4L, 12, 1L);
        DriveLedger c = driveWith(3, 10, 6L, 11, 5L);

        List<DriveLedger> bad = emptyBatch();
        bad.set(0, a);
        bad.set(2, b);
        bad.set(5, new DriveLedger(a.id()));
        String before = snapshot(ledger);
        assertEquals(StorageFeedback.DRIVE_DUPLICATE, ledger.diagnoseMountAll(bad));
        assertFalse(ledger.canMountAll(bad));
        assertFalse(ledger.mountAll(bad));
        assertEquals(before, snapshot(ledger));
        assertEquals(5L, ledger.revision());
        assertEquals(0, ledger.driveCount());
        assertEquals(0, ledger.totalCount());
        assertEquals(0, ledger.typeCount());
        assertNull(ledger.driveAt(0));
        assertNull(ledger.driveAt(2));
        assertNull(ledger.driveAt(5));
        assertEquals(2L, a.get(10));
        assertEquals(4L, b.get(10));
        assertEquals(1L, b.get(12));
        assertInvariants(ledger);

        List<DriveLedger> good = emptyBatch();
        good.set(0, a);
        good.set(4, b);
        good.set(9, c);
        assertEquals(StorageFeedback.OK, ledger.diagnoseMountAll(good));
        assertTrue(ledger.canMountAll(good));
        assertEquals(before, snapshot(ledger));
        assertEquals(5L, ledger.revision());
        assertTrue(ledger.mountAll(good));
        assertEquals(6L, ledger.revision());
        assertEquals(3, ledger.driveCount());
        assertEquals(3 * 2048, ledger.typeCapacity());
        assertEquals(3, ledger.typeCount());
        assertEquals(12L, ledger.getCount(10));
        assertEquals(8L, ledger.getCount(11));
        assertEquals(1L, ledger.getCount(12));
        assertEquals(21L, ledger.totalCount());
        assertEquals(0, ledger.homeSlotOf(10));
        assertEquals(0, ledger.homeSlotOf(11));
        assertEquals(4, ledger.homeSlotOf(12));
        assertSame(a, ledger.driveAt(0));
        assertSame(b, ledger.driveAt(4));
        assertSame(c, ledger.driveAt(9));
        assertNull(ledger.driveAt(1));
        assertInvariants(ledger);

        // The same batch again fails on occupied slots and changes nothing.
        String mounted = snapshot(ledger);
        assertEquals(StorageFeedback.DRIVE_OCCUPIED, ledger.diagnoseMountAll(good));
        assertFalse(ledger.mountAll(good));
        assertEquals(6L, ledger.revision());
        assertEquals(mounted, snapshot(ledger));

        // Empty and all-null batches are valid no-ops and leave the revision untouched.
        assertEquals(StorageFeedback.OK, ledger.diagnoseMountAll(List.of()));
        assertTrue(ledger.canMountAll(List.of()));
        assertTrue(ledger.mountAll(List.of()));
        List<DriveLedger> allNull = emptyBatch();
        assertEquals(StorageFeedback.OK, ledger.diagnoseMountAll(allNull));
        assertTrue(ledger.canMountAll(allNull));
        assertTrue(ledger.mountAll(allNull));
        assertEquals(6L, ledger.revision());
        assertEquals(mounted, snapshot(ledger));

        DriveLedger returned = ledger.unmount(4);
        assertSame(b, returned);
        assertEquals(7L, ledger.revision());
        assertEquals(8L, ledger.getCount(10));
        assertEquals(8L, ledger.getCount(11));
        assertEquals(0L, ledger.getCount(12));
        assertEquals(-1, ledger.homeSlotOf(12));
        List<DriveLedger> remount = emptyBatch();
        remount.set(7, returned);
        assertTrue(ledger.mountAll(remount));
        assertEquals(8L, ledger.revision());
        assertEquals(12L, ledger.getCount(10));
        assertEquals(8L, ledger.getCount(11));
        assertEquals(1L, ledger.getCount(12));
        assertEquals(21L, ledger.totalCount());
        assertEquals(0, ledger.homeSlotOf(10));
        assertEquals(0, ledger.homeSlotOf(11));
        assertEquals(7, ledger.homeSlotOf(12));
        assertSame(b, ledger.driveAt(7));
        assertInvariants(ledger);
    }

    @Test
    void unmountRetainsDriveAndDriveMovesBetweenChannels() {
        ChannelLedger channelA = new ChannelLedger(0L);
        DriveLedger d0 = driveWith(1, 10, 5L);
        DriveLedger d1 = driveWith(2, 10, 7L, 11, 9L);
        assertTrue(channelA.mount(0, d0));
        assertTrue(channelA.mount(1, d1));
        assertEquals(2L, channelA.revision());
        long d0Revision = d0.revision();
        long d1Revision = d1.revision();
        assertEquals(1L, d0Revision);
        assertEquals(2L, d1Revision);
        assertInvariants(channelA);

        DriveLedger detached = channelA.unmount(0);
        assertSame(d0, detached);
        assertEquals(3L, channelA.revision());
        assertEquals(1, channelA.driveCount());
        assertEquals(2048, channelA.typeCapacity());
        assertEquals(2, channelA.typeCount());
        assertEquals(7L, channelA.getCount(10));
        assertEquals(9L, channelA.getCount(11));
        assertEquals(16L, channelA.totalCount());
        assertEquals(1, channelA.homeSlotOf(10));
        assertEquals(1, channelA.homeSlotOf(11));
        assertNull(channelA.driveAt(0));
        assertEquals(d0Revision, d0.revision());
        assertEquals(5L, d0.get(10));
        assertEquals(1, d0.typeCount());
        assertEquals(5L, d0.totalCount());
        assertInvariants(channelA);

        ChannelLedger channelB = new ChannelLedger(100L);
        DriveLedger existing = driveWith(3, 11, 2L, 12, 4L);
        assertTrue(channelB.mount(3, existing));
        assertEquals(101L, channelB.revision());
        assertTrue(channelB.mount(6, d0));
        assertEquals(102L, channelB.revision());
        assertEquals(2, channelB.driveCount());
        assertEquals(6, channelB.homeSlotOf(10));
        assertEquals(3, channelB.homeSlotOf(11));
        assertEquals(3, channelB.homeSlotOf(12));
        assertEquals(5L, channelB.getCount(10));
        assertEquals(2L, channelB.getCount(11));
        assertEquals(4L, channelB.getCount(12));
        assertEquals(11L, channelB.totalCount());
        assertInvariants(channelB);

        // Extracting from channel B changes only B's aggregate and the moved drive.
        assertEquals(2L, channelB.extract(10, 2L, false));
        assertEquals(6, channelB.homeSlotOf(10));
        assertEquals(3L, d0.get(10));
        assertEquals(3L, channelB.getCount(10));
        assertEquals(9L, channelB.totalCount());
        assertEquals(d0Revision + 1L, d0.revision());
        assertEquals(103L, channelB.revision());
        assertEquals(3L, channelA.revision());
        assertEquals(7L, channelA.getCount(10));
        assertEquals(16L, channelA.totalCount());
        assertInvariants(channelA);
        assertInvariants(channelB);

        DriveLedger second = channelA.unmount(1);
        assertSame(d1, second);
        assertEquals(4L, channelA.revision());
        assertEquals(0, channelA.driveCount());
        assertEquals(0, channelA.typeCount());
        assertEquals(0L, channelA.totalCount());
        assertEquals(0, channelA.typeCapacity());
        assertInvariants(channelA);

        // Channel B already holds both types: existing homes stay even though the new slot index is lower.
        assertTrue(channelB.mount(1, d1));
        assertEquals(104L, channelB.revision());
        assertEquals(3, channelB.homeSlotOf(11));
        assertEquals(6, channelB.homeSlotOf(10));
        assertEquals(7L, d1.get(10));
        assertEquals(9L, d1.get(11));
        assertEquals(2L, d1.revision());
        assertEquals(10L, channelB.getCount(10));
        assertEquals(11L, channelB.getCount(11));
        assertEquals(4L, channelB.getCount(12));
        assertEquals(25L, channelB.totalCount());
        assertEquals(3, channelB.driveCount());
        assertEquals(3 * 2048, channelB.typeCapacity());
        assertInvariants(channelB);

        // Slot 1 is now the first drive with a free type slot, so a new type lands there.
        assertEquals(3L, channelB.insert(99, 3L, false));
        assertEquals(105L, channelB.revision());
        assertEquals(1, channelB.homeSlotOf(99));
        assertEquals(3L, d1.get(99));
        assertEquals(3, d1.typeCount());
        assertEquals(28L, channelB.totalCount());
        assertInvariants(channelB);
        assertInvariants(channelA);
    }

    @Test
    void unmountInvalidOrEmptySlotIsNoOp() {
        ChannelLedger ledger = new ChannelLedger(9L);
        assertTrue(ledger.mount(0, driveWith(1, 4, 8L)));
        long revision = ledger.revision();
        String before = snapshot(ledger);
        for (int slot : new int[] {-1, -100, 1, 2, 9, 10, 11, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertNull(ledger.unmount(slot));
            assertEquals(revision, ledger.revision());
            assertEquals(before, snapshot(ledger));
        }
        DriveLedger removed = ledger.unmount(0);
        assertNotNull(removed);
        assertEquals(revision + 1L, ledger.revision());
        String after = snapshot(ledger);
        assertNull(ledger.unmount(0));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(after, snapshot(ledger));
        assertInvariants(ledger);
    }

    @Test
    void revisionAdvancesOnlyOnEffectiveMutations() {
        ChannelLedger ledger = new ChannelLedger(40L);
        assertEquals(40L, ledger.revision());
        DriveLedger d0 = drive(1);
        assertTrue(ledger.mount(0, d0));
        assertEquals(41L, ledger.revision());

        assertEquals(0L, ledger.insert(-1, 5L, false));
        assertEquals(0L, ledger.insert(Integer.MIN_VALUE, 5L, false));
        assertEquals(0L, ledger.insert(0, 0L, false));
        assertEquals(0L, ledger.insert(0, -5L, false));
        assertEquals(0L, ledger.insert(0, Long.MIN_VALUE, false));
        assertEquals(41L, ledger.revision());
        assertEquals(5L, ledger.insert(0, 5L, true));
        assertEquals(41L, ledger.revision());
        assertEquals(5L, ledger.insert(0, 5L, false));
        assertEquals(42L, ledger.revision());

        assertEquals(0L, ledger.extract(-1, 1L, false));
        assertEquals(0L, ledger.extract(0, 0L, false));
        assertEquals(0L, ledger.extract(0, -1L, false));
        assertEquals(0L, ledger.extract(1, 1L, false));
        assertEquals(42L, ledger.revision());
        assertEquals(3L, ledger.extract(0, 3L, true));
        assertEquals(42L, ledger.revision());
        assertEquals(5L, ledger.extract(0, 100L, false));
        assertEquals(43L, ledger.revision());
        assertEquals(0, ledger.typeCount());
        assertEquals(0L, ledger.totalCount());

        // The drained type is forgotten, so inserting it again is a fresh, effective insert.
        assertEquals(1L, ledger.insert(0, 1L, false));
        assertEquals(44L, ledger.revision());

        String beforeFailures = snapshot(ledger);
        assertFalse(ledger.mount(-1, driveWith(9, 3, 1L)));
        assertFalse(ledger.mount(0, driveWith(9, 3, 1L)));
        assertFalse(ledger.mount(1, new DriveLedger(d0.id())));
        assertFalse(ledger.mount(1, null));
        assertFalse(ledger.mountAll(null));
        List<DriveLedger> rejectedBatch = emptyBatch();
        rejectedBatch.set(2, new DriveLedger(d0.id()));
        assertFalse(ledger.mountAll(rejectedBatch));
        assertEquals(44L, ledger.revision());
        assertEquals(beforeFailures, snapshot(ledger));

        // A drive with no free type slot cannot accept a new type, which is also not a revision event.
        DriveLedger full = drive(50);
        ChannelLedger other = new ChannelLedger(0L);
        assertTrue(other.mount(0, full));
        other.unmount(0);
        for (int typeId = 0; typeId < StorageLimits.TYPES_PER_DRIVE; typeId++) {
            full.add(typeId, 1L);
        }
        assertTrue(other.mount(0, full));
        long otherRevision = other.revision();
        assertEquals(0L, other.insert(99999, 1L, false));
        assertEquals(otherRevision, other.revision());

        assertNull(ledger.unmount(1));
        assertNull(ledger.unmount(-1));
        assertNull(ledger.unmount(10));
        assertEquals(44L, ledger.revision());
        DriveLedger out = ledger.unmount(0);
        assertSame(d0, out);
        assertEquals(45L, ledger.revision());
        assertNull(ledger.unmount(0));
        assertEquals(45L, ledger.revision());

        List<DriveLedger> batch = emptyBatch();
        batch.set(1, driveWith(2, 7, 1L));
        batch.set(3, driveWith(3, 8, 2L));
        assertTrue(ledger.mountAll(batch));
        assertEquals(46L, ledger.revision());
        assertTrue(ledger.mountAll(List.of()));
        assertEquals(46L, ledger.revision());
        assertTrue(ledger.mountAll(emptyBatch()));
        assertEquals(46L, ledger.revision());
        assertEquals(4L, ledger.insert(7, 4L, false));
        assertEquals(47L, ledger.revision());
        assertEquals(1L, ledger.extract(8, 1L, false));
        assertEquals(48L, ledger.revision());
        assertEquals(6L, ledger.totalCount());
        assertInvariants(ledger);

        ledger.restoreRevision(1234L);
        assertEquals(1234L, ledger.revision());
        ledger.restoreRevision(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, ledger.revision());
        ledger.restoreRevision(-5L);
        assertEquals(0L, ledger.revision());
        ledger.restoreRevision(17L);
        assertEquals(17L, ledger.revision());
        assertInvariants(ledger);
    }

    @Test
    void randomizedOperationsPreserveInvariantsWithFixedSeed() {
        Random random = new Random(RANDOM_SEED);
        ChannelLedger ledger = new ChannelLedger(17L);
        assertEquals(17L, ledger.revision());
        List<DriveLedger> loose = new ArrayList<>();
        int nextId = 1;
        int typeUniverse = 48;
        for (int i = 0; i < 3; i++) {
            DriveLedger drive = new DriveLedger(uuid(nextId++));
            int entries = 1 + random.nextInt(6);
            for (int j = 0; j < entries; j++) {
                drive.add(random.nextInt(12), 1L + random.nextInt(1_000_000));
            }
            loose.add(drive);
        }
        long expectedRevision = 17L;
        int[] initialSlots = {7, 1, 4};
        for (int i = 0; i < initialSlots.length; i++) {
            DriveLedger drive = loose.remove(random.nextInt(loose.size()));
            assertTrue(ledger.mount(initialSlots[i], drive));
            expectedRevision++;
        }
        assertEquals(expectedRevision, ledger.revision());
        assertInvariants(ledger);

        long[] specialAmounts = {
                1L, 2L, 3L, 5L, 17L, 100L, 4096L, 1_000_000_007L, Long.MAX_VALUE / 3,
                Long.MAX_VALUE - 1L, Long.MAX_VALUE, 0L, -1L, Long.MIN_VALUE
        };
        int[] opCounts = new int[5];
        for (int step = 0; step < 4000; step++) {
            long revisionBefore = ledger.revision();
            int op = random.nextInt(100);
            if (op < 34) {
                opCounts[0]++;
                int typeId = random.nextInt(20) == 0 ? -1 - random.nextInt(5) : random.nextInt(typeUniverse);
                long amount = random.nextInt(50) == 0
                        ? specialAmounts[random.nextInt(specialAmounts.length)]
                        : 1L + random.nextInt(500);
                boolean simulate = random.nextInt(5) == 0;
                long got = ledger.insert(typeId, amount, simulate);
                assertTrue(got >= 0L);
                if (typeId < 0 || amount <= 0L) {
                    assertEquals(0L, got);
                    assertEquals(revisionBefore, ledger.revision());
                } else if (simulate || got == 0L) {
                    assertEquals(revisionBefore, ledger.revision());
                } else {
                    assertTrue(got <= amount);
                    assertEquals(revisionBefore + 1L, ledger.revision());
                }
            } else if (op < 62) {
                opCounts[1]++;
                int typeId = random.nextInt(20) == 0 ? -1 - random.nextInt(5) : random.nextInt(typeUniverse + 5);
                long amount = random.nextInt(50) == 0
                        ? specialAmounts[random.nextInt(specialAmounts.length)]
                        : 1L + random.nextInt(500);
                boolean simulate = random.nextInt(5) == 0;
                long beforeCount = ledger.getCount(typeId);
                long got = ledger.extract(typeId, amount, simulate);
                assertTrue(got >= 0L);
                if (amount > 0L) {
                    assertTrue(got <= Math.min(amount, beforeCount), "extract returned more than held");
                }
                if (typeId < 0 || amount <= 0L || beforeCount == 0L) {
                    assertEquals(0L, got);
                }
                if (simulate || got == 0L) {
                    assertEquals(revisionBefore, ledger.revision());
                } else {
                    assertEquals(revisionBefore + 1L, ledger.revision());
                }
            } else if (op < 82) {
                opCounts[2]++;
                DriveLedger drive;
                if (!loose.isEmpty() && random.nextInt(4) != 0) {
                    drive = loose.get(random.nextInt(loose.size()));
                } else {
                    DriveLedger fresh = new DriveLedger(uuid(nextId++));
                    int entries = random.nextInt(8);
                    for (int j = 0; j < entries; j++) {
                        fresh.add(random.nextInt(typeUniverse + 8), 1L + random.nextInt(10_000));
                    }
                    if (random.nextInt(8) == 0) {
                        fresh.add(typeUniverse + 100 + random.nextInt(4), Long.MAX_VALUE - random.nextInt(1000));
                    }
                    loose.add(fresh);
                    drive = fresh;
                }
                int slot = random.nextInt(ChannelLedger.SLOTS + 2) - 1;
                boolean mounted = ledger.mount(slot, drive);
                if (mounted) {
                    assertTrue(loose.remove(drive));
                    assertEquals(revisionBefore + 1L, ledger.revision());
                } else {
                    assertEquals(revisionBefore, ledger.revision());
                }
            } else if (op < 95) {
                opCounts[3]++;
                int slot = random.nextInt(ChannelLedger.SLOTS + 1);
                DriveLedger removed = ledger.unmount(slot);
                if (removed != null) {
                    loose.add(removed);
                    assertEquals(revisionBefore + 1L, ledger.revision());
                } else {
                    assertEquals(revisionBefore, ledger.revision());
                }
            } else {
                opCounts[4]++;
                List<DriveLedger> batch = emptyBatch();
                int picks = 1 + random.nextInt(4);
                for (int j = 0; j < picks; j++) {
                    if (loose.isEmpty() || random.nextInt(3) == 0) {
                        DriveLedger fresh = new DriveLedger(uuid(nextId++));
                        int entries = 1 + random.nextInt(4);
                        for (int k = 0; k < entries; k++) {
                            fresh.add(random.nextInt(typeUniverse + 8), 1L + random.nextInt(5000));
                        }
                        loose.add(fresh);
                    }
                    DriveLedger drive = loose.get(random.nextInt(loose.size()));
                    batch.set(random.nextInt(ChannelLedger.SLOTS), drive);
                }
                List<DriveLedger> actual = new ArrayList<>(batch);
                if (random.nextInt(6) == 0) {
                    int from = random.nextInt(ChannelLedger.SLOTS);
                    int to = random.nextInt(ChannelLedger.SLOTS);
                    actual.set(to, actual.get(from));
                }
                boolean any = false;
                for (DriveLedger drive : actual) {
                    if (drive != null) {
                        any = true;
                        break;
                    }
                }
                StorageFeedback diagnosis = ledger.diagnoseMountAll(actual);
                assertEquals(diagnosis == StorageFeedback.OK, ledger.canMountAll(actual));
                boolean accepted = ledger.mountAll(actual);
                assertEquals(diagnosis == StorageFeedback.OK, accepted);
                if (accepted) {
                    for (DriveLedger drive : actual) {
                        if (drive != null) {
                            assertTrue(loose.remove(drive));
                        }
                    }
                    assertEquals(revisionBefore + (any ? 1L : 0L), ledger.revision());
                } else {
                    assertEquals(revisionBefore, ledger.revision());
                }
            }
            assertInvariants(ledger);
        }
        for (int count : opCounts) {
            assertTrue(count > 0, "each operation kind should be exercised");
        }
        // The random run must actually have mounted and unmounted drives repeatedly.
        assertTrue(opCounts[3] > 10);
        if (ledger.driveAt(0) != null) {
            assertNotNull(ledger.unmount(0));
        }
        if (ledger.driveAt(1) != null) {
            assertNotNull(ledger.unmount(1));
        }
        DriveLedger probe = new DriveLedger(uuid(999_999));
        assertTrue(ledger.mount(0, probe));
        assertInvariants(ledger);
    }

    @Test
    void typeGenerationChangesOnNewTypeInsertButNotOnCountEdits() {
        ChannelLedger ledger = new ChannelLedger(0L);
        assertTrue(ledger.mount(0, new DriveLedger(uuid(1))));
        long generation = ledger.typeGeneration();
        assertEquals(10L, ledger.insert(7, 10L, false));
        assertEquals(generation + 1L, ledger.typeGeneration());
        // Growing or partially removing an existing type changes counts/revision only.
        assertEquals(5L, ledger.insert(7, 5L, false));
        assertEquals(6L, ledger.extract(7, 6L, false));
        assertEquals(generation + 1L, ledger.typeGeneration());
        // Draining removes the id; a later insertion makes it newly present again.
        assertEquals(9L, ledger.extract(7, 9L, false));
        assertEquals(generation + 1L, ledger.typeGeneration());
        assertEquals(1L, ledger.insert(7, 1L, false));
        assertEquals(generation + 2L, ledger.typeGeneration());
    }

    @Test
    void mountingUnmountingAndBatchMountingDrivesInvalidateTypeGeneration() {
        ChannelLedger ledger = new ChannelLedger(0L);
        DriveLedger drive = new DriveLedger(uuid(1));
        assertEquals(123L, drive.add(7, 123L));
        long generation = ledger.typeGeneration();
        assertTrue(ledger.mount(0, drive));
        assertEquals(generation + 1L, ledger.typeGeneration());
        assertEquals(123L, ledger.getCount(7));
        assertNotNull(ledger.unmount(0));
        assertEquals(generation + 2L, ledger.typeGeneration());
        assertEquals(0L, ledger.getCount(7));
        assertTrue(ledger.mountAll(Collections.singletonList(drive)));
        assertEquals(generation + 3L, ledger.typeGeneration());
        assertEquals(123L, ledger.getCount(7));
    }
}
