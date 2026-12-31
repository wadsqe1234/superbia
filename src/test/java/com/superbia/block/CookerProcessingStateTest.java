package com.superbia.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure pressure/consumption/production cycle checks for the cooker and its blocked-output retry path. */
class CookerProcessingStateTest {
    @Test
    void consumesAtMostSixteenItemsPerTickAndAddsTheirPressure() {
        CookerLavaStorage lava = new CookerLavaStorage();
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult first = state.tick(20, 1, produced -> true);
        assertEquals(16, first.consumed());
        assertEquals(0, first.produced());
        assertEquals(4, first.remainingInput());
        assertEquals(16, first.progress());
        assertTrue(first.changed());
        CookerProcessingState.TickResult second = state.tick(4, 1, produced -> true);
        assertEquals(4, second.consumed());
        assertEquals(0, second.remainingInput());
        assertEquals(20, second.progress());
    }

    @Test
    void fourPointInputProducesOncePerCompletedCycleAndDeductsExactlyOneHundredLava() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(2500, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult result = state.tick(20, 4, produced -> true);
        assertEquals(16, result.consumed());
        assertEquals(1, result.produced());
        assertEquals(4, result.remainingInput());
        assertEquals(0, result.progress());
        assertEquals(2400, result.lava());
        assertEquals(2400, lava.get());
    }

    @Test
    void sixteenFourPointItemsYieldOneOutputPerTickAndCyclesContinueNextTick() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(1000, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult first = state.tick(32, 4, produced -> true);
        assertEquals(16, first.consumed());
        assertEquals(1, first.produced());
        assertEquals(16, first.remainingInput());
        assertEquals(0, first.progress());
        assertEquals(900, lava.get());
        CookerProcessingState.TickResult second = state.tick(16, 4, produced -> true);
        assertEquals(16, second.consumed());
        assertEquals(1, second.produced());
        assertEquals(0, second.remainingInput());
        assertEquals(0, second.progress());
        assertEquals(800, lava.get());
    }

    @Test
    void insufficientLavaPausesAtFullPressureAndResumesWhenLavaIsAdded() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(99, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult blocked = state.tick(20, 4, produced -> true);
        assertEquals(16, blocked.consumed());
        assertEquals(0, blocked.produced());
        assertEquals(64, blocked.progress());
        assertEquals(99, lava.get());
        assertTrue(blocked.changed());

        CookerProcessingState.TickResult resting = state.tick(4, 4, produced -> true);
        assertEquals(0, resting.consumed());
        assertEquals(0, resting.produced());
        assertEquals(64, resting.progress());
        assertFalse(resting.changed());

        // Lava is now sufficient: settle the pending output first, then keep consuming input.
        lava.fill(1, true);
        CookerProcessingState.TickResult resumed = state.tick(4, 4, produced -> true);
        assertEquals(1, resumed.produced());
        assertEquals(4, resumed.consumed());
        assertEquals(16, resumed.progress());
        assertEquals(0, lava.get());
        assertTrue(resumed.changed());
    }

    @Test
    void fullOutputStopsBeforeOverConsumingAndKeepsSurplusForRecovery() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(1000, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        state.setProgress(63);
        CookerProcessingState.TickResult blocked = state.tick(5, 4, produced -> false);
        assertEquals(1, blocked.consumed());
        assertEquals(0, blocked.produced());
        assertEquals(67, blocked.progress(), "the full 4-point surplus must be preserved");
        assertEquals(4, blocked.remainingInput());
        assertEquals(1000, lava.get());
        assertTrue(blocked.changed());

        CookerProcessingState.TickResult stillBlocked = state.tick(4, 4, produced -> false);
        assertEquals(0, stillBlocked.consumed(), "no further input may be consumed while output is blocked");
        assertEquals(0, stillBlocked.produced());
        assertEquals(67, stillBlocked.progress());
        assertEquals(4, stillBlocked.remainingInput());
        assertFalse(stillBlocked.changed());

        CookerProcessingState.TickResult resumed = state.tick(4, 4, produced -> true);
        assertEquals(1, resumed.produced());
        assertEquals(4, resumed.consumed());
        assertEquals(19, resumed.progress(), "pending output spends 64, then four blackstone add 16");
        assertEquals(0, resumed.remainingInput());
        assertEquals(900, lava.get());
        assertTrue(resumed.changed());
    }

    @Test
    void emptyInputWithPendingPressureStillProducesAndMarksChanged() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(100, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        state.setProgress(64);
        CookerProcessingState.TickResult result = state.tick(0, 0, produced -> true);
        assertEquals(0, result.consumed());
        assertEquals(1, result.produced());
        assertEquals(0, result.progress());
        assertEquals(0, result.remainingInput());
        assertEquals(0, result.lava());
        assertTrue(result.changed());
    }

    @Test
    void zeroPointInputStillSettlesPendingWithoutConsuming() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(100, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        state.setProgress(64);
        CookerProcessingState.TickResult result = state.tick(10, 0, produced -> true);
        assertEquals(0, result.consumed());
        assertEquals(1, result.produced());
        assertEquals(0, result.progress());
        assertEquals(10, result.remainingInput());
        assertEquals(0, result.lava());
        assertTrue(result.changed());
    }

    @Test
    void pendingOutputRetriesWithEmptyInputAfterOutputClears() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(200, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        state.setProgress(64);
        boolean[] outputFull = {true};
        CookerProcessingState.TickResult blocked = state.tick(0, 0, produced -> !outputFull[0]);
        assertEquals(0, blocked.consumed());
        assertEquals(0, blocked.produced());
        assertEquals(64, blocked.progress());
        assertFalse(blocked.changed());

        outputFull[0] = false;
        CookerProcessingState.TickResult resumed = state.tick(0, 0, produced -> !outputFull[0]);
        assertEquals(0, resumed.consumed());
        assertEquals(1, resumed.produced());
        assertEquals(0, resumed.progress());
        assertEquals(100, lava.get());
        assertTrue(resumed.changed());
    }

    @Test
    void emptyInputWithoutPendingProgressIsNoOp() {
        CookerProcessingState state = new CookerProcessingState(new CookerLavaStorage());
        CookerProcessingState.TickResult empty = state.tick(0, 4, produced -> true);
        assertEquals(0, empty.consumed());
        assertEquals(0, empty.produced());
        assertFalse(empty.changed());
        CookerProcessingState.TickResult invalid = state.tick(10, 0, produced -> true);
        assertEquals(0, invalid.consumed());
        assertEquals(0, invalid.produced());
        assertEquals(10, invalid.remainingInput());
        assertEquals(0, invalid.progress());
        assertFalse(invalid.changed());
    }
}
