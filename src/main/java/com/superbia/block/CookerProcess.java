package com.superbia.block;

/**
 * Pure state transition for the Nether Pressure Cooker's pressure loop.
 *
 * <p>Pending production is attempted before any input is consumed, and it is retried on every
 * later call even when the input slot is empty. A failed production attempt (full output slot or
 * not enough lava) therefore pauses the machine without consuming more materials; once the
 * blocking condition is removed, the stored progress is produced normally.</p>
 */
public final class CookerProcess {
    /** Pressure needed for one Ancient Debris. */
    public static final int TARGET = 64;

    /** Maximum input items consumed per tick, matching the original machine rate. */
    public static final int MAX_INPUT_PER_STEP = 16;

    @FunctionalInterface
    public interface Producer {
        /** Attempts one output; returns false when the output slot or lava tank blocks it. */
        boolean tryProduce();
    }

    /** Result of one processing step: the new pressure and how many input items were consumed. */
    public record Step(int progress, int consumed) {}

    private CookerProcess() {}

    public static Step step(int progress, boolean hasCatalyst, int inputCount, int points, Producer producer) {
        if (!hasCatalyst) {
            return new Step(Math.max(0, progress), 0);
        }

        int pressure = Math.max(0, progress);

        // Always settle pending production first, even with an empty input slot.
        while (pressure >= TARGET) {
            if (!producer.tryProduce()) {
                return new Step(pressure, 0);
            }
            pressure -= TARGET;
        }

        int remaining = Math.max(0, inputCount);
        if (remaining == 0 || points <= 0) {
            return new Step(pressure, 0);
        }

        int consumed = 0;
        while (remaining > 0 && consumed < MAX_INPUT_PER_STEP && pressure < TARGET) {
            remaining--;
            consumed++;
            pressure += points;
            if (pressure >= TARGET) {
                if (!producer.tryProduce()) {
                    // Keep the exact surplus and stop consuming input until output/lava is available.
                    break;
                }
                pressure -= TARGET;
            }
        }
        return new Step(pressure, consumed);
    }
}
