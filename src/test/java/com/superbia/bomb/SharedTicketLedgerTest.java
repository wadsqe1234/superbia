package com.superbia.bomb;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JDK checks for owner-safe sharing of target 26 type+level-deduplicated tickets. */
class SharedTicketLedgerTest {
    @Test
    void physicalAddOnlyForFirstHolderAndRemoveOnlyForLast() {
        SharedTicketLedger<String> ledger = new SharedTicketLedger<>();
        assertTrue(ledger.acquire("chunk-a"));
        assertFalse(ledger.acquire("chunk-a"));
        assertFalse(ledger.acquire("chunk-a"));
        assertEquals(3, ledger.count("chunk-a"));
        assertFalse(ledger.release("chunk-a"));
        assertFalse(ledger.release("chunk-a"));
        assertEquals(1, ledger.count("chunk-a"));
        assertTrue(ledger.release("chunk-a"));
        assertEquals(0, ledger.count("chunk-a"));
        assertFalse(ledger.release("chunk-a"));
        assertEquals(0, ledger.distinctKeys());
    }

    @Test
    void independentChunksCoexistAndDuplicateAcquireResetsNothingPhysically() {
        SharedTicketLedger<Long> ledger = new SharedTicketLedger<>();
        long a = 1L;
        long b = 2L;
        assertTrue(ledger.acquire(a));
        assertTrue(ledger.acquire(b));
        assertFalse(ledger.acquire(a));
        assertEquals(2, ledger.distinctKeys());
        assertTrue(ledger.release(b));
        assertEquals(2, ledger.count(a));
        assertEquals(1, ledger.distinctKeys());
        assertFalse(ledger.release(a));
        assertTrue(ledger.release(a));
        assertEquals(0, ledger.distinctKeys());
    }
}
