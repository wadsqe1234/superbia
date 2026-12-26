package com.superbia.api.storage;

import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.DriveLedger;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageLedgerWriterTest {
    private static ChannelLedger ledgerWithDrive() {
        ChannelLedger ledger = new ChannelLedger(0L);
        assertEquals(true, ledger.mount(0, new DriveLedger(UUID.randomUUID())));
        return ledger;
    }

    @Test
    void existingTypeSimulateDoesNotMutateAndRealInsertCreditsOnce() {
        ChannelLedger ledger = ledgerWithDrive();
        assertEquals(10L, ledger.insert(7, 10L, false));
        long revision = ledger.revision();
        AtomicInteger allocations = new AtomicInteger();
        assertEquals(25L, StorageLedgerWriter.insert(ledger, 7, -1, 25L, true, () -> {
            allocations.incrementAndGet();
            return 7;
        }));
        assertEquals(revision, ledger.revision());
        assertEquals(10L, ledger.totalCount());
        assertEquals(10L, ledger.getCount(7));
        assertEquals(0, allocations.get());

        assertEquals(25L, StorageLedgerWriter.insert(ledger, 7, -1, 25L, false, () -> {
            allocations.incrementAndGet();
            return 7;
        }));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(35L, ledger.totalCount());
        assertEquals(35L, ledger.getCount(7));
        assertEquals(0, allocations.get());
    }

    @Test
    void newTypeSimulateDoesNotInternAndRealInsertCreatesOnce() {
        ChannelLedger ledger = ledgerWithDrive();
        long revision = ledger.revision();
        AtomicInteger allocations = new AtomicInteger();
        assertEquals(12L, StorageLedgerWriter.insert(ledger, -1, 42, 12L, true, () -> {
            allocations.incrementAndGet();
            return 42;
        }));
        assertEquals(0, allocations.get());
        assertEquals(0L, ledger.totalCount());
        assertEquals(0, ledger.typeCount());
        assertEquals(revision, ledger.revision());

        assertEquals(12L, StorageLedgerWriter.insert(ledger, -1, 42, 12L, false, () -> {
            allocations.incrementAndGet();
            return 42;
        }));
        assertEquals(1, allocations.get());
        assertEquals(12L, ledger.totalCount());
        assertEquals(12L, ledger.getCount(42));
        assertEquals(1, ledger.typeCount());
        assertEquals(revision + 1L, ledger.revision());
    }

    @Test
    void existingTypeIsTruncatedAtLongMaxAndStillCreditsOnce() {
        ChannelLedger ledger = ledgerWithDrive();
        assertEquals(Long.MAX_VALUE - 5L, ledger.insert(7, Long.MAX_VALUE - 5L, false));
        long revision = ledger.revision();
        assertEquals(5L, StorageLedgerWriter.insert(ledger, 7, -1, 10L, true, null));
        assertEquals(revision, ledger.revision());
        assertEquals(Long.MAX_VALUE - 5L, ledger.totalCount());
        assertEquals(5L, StorageLedgerWriter.insert(ledger, 7, -1, 10L, false, null));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
        assertEquals(Long.MAX_VALUE, ledger.getCount(7));
        assertEquals(0L, StorageLedgerWriter.insert(ledger, 7, -1, 1L, true, null));
        assertEquals(0L, StorageLedgerWriter.insert(ledger, 7, -1, 1L, false, null));
        assertEquals(revision + 1L, ledger.revision());
        assertEquals(Long.MAX_VALUE, ledger.totalCount());
    }

    @Test
    void newTypeIsRejectedWithoutFreeSlotAndAllocatorIsNotCalled() {
        ChannelLedger ledger = ledgerWithDrive();
        for (int typeId = 0; typeId < 2048; typeId++) {
            assertEquals(1L, ledger.insert(typeId, 1L, false));
        }
        assertEquals(2048, ledger.typeCount());
        assertEquals(false, ledger.hasFreeTypeSlotOnSomeDrive());
        long revision = ledger.revision();
        AtomicInteger allocations = new AtomicInteger();
        assertEquals(0L, StorageLedgerWriter.insert(ledger, -1, 2048, 5L, false, () -> {
            allocations.incrementAndGet();
            return 2048;
        }));
        assertEquals(0, allocations.get());
        assertEquals(revision, ledger.revision());
        assertEquals(2048L, ledger.totalCount());
        assertEquals(2048, ledger.typeCount());
    }
}
