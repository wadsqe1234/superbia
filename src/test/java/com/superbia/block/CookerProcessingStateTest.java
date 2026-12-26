package com.superbia.block;

import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure pressure/consumption/production cycle checks extracted from the legacy cooker BE. */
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
    void insufficientLavaConsumesTriggerItemThenRestsAtTarget() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(99, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult blocked = state.tick(20, 4, produced -> true);
        assertEquals(16, blocked.consumed());
        assertEquals(0, blocked.produced());
        assertEquals(64, blocked.progress());
        assertEquals(99, lava.get());
        CookerProcessingState.TickResult resting = state.tick(4, 4, produced -> true);
        assertEquals(0, resting.consumed());
        assertEquals(0, resting.produced());
        assertEquals(64, resting.progress());
        assertFalse(resting.changed());
    }

    @Test
    void fullOutputUsesPredicateAndStopsBeforeConsumingRemainingInput() {
        CookerLavaStorage lava = new CookerLavaStorage();
        lava.fill(1000, true);
        CookerProcessingState state = new CookerProcessingState(lava);
        CookerProcessingState.TickResult result = state.tick(20, 4, produced -> false);
        assertEquals(16, result.consumed());
        assertEquals(0, result.produced());
        assertEquals(4, result.remainingInput());
        assertEquals(64, result.progress());
        assertEquals(1000, lava.get());
        assertEquals(0, state.tick(4, 4, produced -> true).consumed());
    }

    @Test
    void emptyInputOrNonPositivePointsAreNoOps() {
        CookerProcessingState state = new CookerProcessingState(new CookerLavaStorage());
        CookerProcessingState.TickResult empty = state.tick(0, 4, produced -> true);
        assertEquals(0, empty.consumed());
        assertFalse(empty.changed());
        CookerProcessingState.TickResult invalid = state.tick(10, 0, produced -> true);
        assertEquals(0, invalid.consumed());
        assertEquals(10, invalid.remainingInput());
        assertEquals(0, invalid.progress());
    }
}
