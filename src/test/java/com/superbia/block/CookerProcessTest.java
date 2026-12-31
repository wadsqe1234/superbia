package com.superbia.block;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for pressure processing and the blocked-output retry path. */
class CookerProcessTest {
    private static final class Producer implements CookerProcess.Producer {
        int attempts;
        int outputs;
        int lava = 1;
        boolean outputFull;

        @Override
        public boolean tryProduce() {
            attempts++;
            if (outputFull || lava <= 0) {
                return false;
            }
            outputs++;
            lava--;
            return true;
        }
    }

    @Test
    void fullOutputRetriesWithEmptyInputAndResumesWhenCleared() {
        Producer producer = new Producer();
        producer.outputFull = true;

        CookerProcess.Step blocked = CookerProcess.step(64, true, 0, 0, producer);
        assertEquals(64, blocked.progress());
        assertEquals(0, blocked.consumed());
        assertEquals(1, producer.attempts, "a full output slot must still attempt production every tick");
        assertEquals(0, producer.outputs);

        producer.outputFull = false;
        CookerProcess.Step resumed = CookerProcess.step(blocked.progress(), true, 0, 0, producer);
        assertEquals(0, resumed.progress(), "pending pressure must produce once the output slot is emptied");
        assertEquals(1, producer.outputs);
    }

    @Test
    void fullOutputStopsConsumingInputAndKeepsSurplusForRecovery() {
        Producer producer = new Producer();
        producer.outputFull = true;

        // 63 + blackstone (4 points) = 67: consume this item, then stop because output is full.
        CookerProcess.Step blocked = CookerProcess.step(63, true, 5, 4, producer);
        assertEquals(67, blocked.progress(), "the full 4-point surplus must be kept");
        assertEquals(1, blocked.consumed());
        assertEquals(1, producer.attempts);

        CookerProcess.Step stillBlocked = CookerProcess.step(67, true, 4, 4, producer);
        assertEquals(67, stillBlocked.progress());
        assertEquals(0, stillBlocked.consumed(), "no further input may be consumed while output is blocked");
        assertEquals(2, producer.attempts);

        producer.outputFull = false;
        CookerProcess.Step resumed = CookerProcess.step(67, true, 4, 4, producer);
        assertEquals(19, resumed.progress(), "pending output consumes 64, then four blackstone add 16");
        assertEquals(4, resumed.consumed());
        assertEquals(1, producer.outputs);
        assertEquals(3, producer.attempts);
    }

    @Test
    void lavaShortageBlocksConsumptionAndRecoversWhenLavaIsAvailable() {
        Producer producer = new Producer();
        producer.lava = 0;

        CookerProcess.Step blocked = CookerProcess.step(64, true, 3, 4, producer);
        assertEquals(64, blocked.progress());
        assertEquals(0, blocked.consumed(), "input must not be consumed when lava prevents production");

        producer.lava = 1;
        CookerProcess.Step resumed = CookerProcess.step(blocked.progress(), true, 3, 4, producer);
        assertEquals(12, resumed.progress(), "pending output clears, then the three inputs add 12");
        assertEquals(3, resumed.consumed());
        assertEquals(1, producer.outputs);
    }

    @Test
    void noCatalystPausesPendingProduction() {
        Producer producer = new Producer();
        CookerProcess.Step paused = CookerProcess.step(64, false, 5, 4, producer);
        assertEquals(64, paused.progress());
        assertEquals(0, paused.consumed());
        assertEquals(0, producer.attempts);
    }

    @Test
    void serverTickUsesCookerProcessAndNoLongerSkipsPendingProgress() throws IOException {
        String blockEntity = Files.readString(
                        Path.of("src/main/java/com/superbia/block/NetherPressureCoreBlockEntity.java"),
                        StandardCharsets.UTF_8)
                .replaceAll("\\s+", "");
        assertTrue(blockEntity.contains(
                "CookerProcess.step(be.progress,be.hasCatalyst(),input.getCount(),pointsOf(input),be::tryProduce)"));
        assertFalse(blockEntity.contains("&&be.progress<TARGET"),
                "the old input loop must not gate on strict progress; pending production needs retries");
    }
}
