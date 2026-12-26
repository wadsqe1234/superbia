package com.superbia.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure amount rules for the 16000 mB cooker tank. */
class CookerLavaStorageTest {
    @Test
    void fillRespectsCapacityAndSimulateDoesNotMutate() {
        CookerLavaStorage storage = new CookerLavaStorage();
        assertEquals(16000, CookerLavaStorage.CAPACITY);
        assertEquals(100, CookerLavaStorage.COST_PER_OUTPUT);
        assertEquals(5000, storage.fill(5000, false));
        assertEquals(0, storage.get());
        assertEquals(5000, storage.fill(5000, true));
        assertEquals(5000, storage.get());
        assertEquals(11000, storage.fill(13000, false));
        assertEquals(5000, storage.get());
        assertEquals(11000, storage.fill(13000, true));
        assertEquals(16000, storage.get());
        assertEquals(0, storage.fill(1, true));
    }

    @Test
    void drainReturnsActualAmountAndSimulationFillsNothing() {
        CookerLavaStorage storage = new CookerLavaStorage();
        storage.fill(2500, true);
        assertEquals(100, storage.drain(100, false));
        assertEquals(2500, storage.get());
        assertEquals(100, storage.drain(100, false));
        assertEquals(2500, storage.get());
        assertEquals(2500, storage.drain(99999, true));
        assertEquals(0, storage.get());
        assertEquals(0, storage.drain(1, true));
        assertEquals(0, storage.fill(-5, true));
        assertEquals(0, storage.drain(-5, true));
    }

    @Test
    void setClampsInvalidAmountsToZeroThroughCapacity() {
        CookerLavaStorage storage = new CookerLavaStorage();
        storage.set(-1);
        assertEquals(0, storage.get());
        storage.set(100);
        assertEquals(100, storage.get());
        storage.set(999999);
        assertEquals(16000, storage.get());
    }
}
