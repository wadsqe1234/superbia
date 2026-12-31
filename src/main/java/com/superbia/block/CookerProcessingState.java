package com.superbia.block;

import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * Pure server-side pressure/production state machine for a formed, catalysed cooker.
 * One tick consumes at most 16 input items, adds their pressure points, and converts every
 * completed 64-point cycle into one output while lava and output capacity allow it.
 * Pending production is retried first on every later tick, even with an empty input slot. A
 * failed attempt (full output slot or insufficient lava) pauses the machine without consuming
 * more input; the exact pressure surplus (64..67) is preserved and processing resumes
 * automatically once output space or lava becomes available.
 */
public final class CookerProcessingState {
    public static final int TARGET = 64;
    public static final int MAX_CONSUME_PER_TICK = 16;
    public static final int COST_PER_OUTPUT = CookerLavaStorage.COST_PER_OUTPUT;

    private final CookerLavaStorage lava;
    private int progress;

    public CookerProcessingState(CookerLavaStorage lava) {
        this.lava = Objects.requireNonNull(lava, "lava");
    }

    public int getProgress() {
        return this.progress;
    }

    /** Mirrors ContainerData/save restore. While blocked, active progress may exceed TARGET by up to 3. */
    public void setProgress(int value) {
        this.progress = value;
    }

    public int getLava() {
        return this.lava.get();
    }

    public CookerLavaStorage lavaStorage() {
        return this.lava;
    }

    public record TickResult(int consumed, int produced, int remainingInput, int progress, int lava) {
        public boolean changed() {
            return this.consumed > 0 || this.produced > 0;
        }
    }

    /**
     * Processes up to one server tick. Caller supplies only when the structure is formed and the
     * ancient-debris catalyst is present. pointsPerItem may be zero for an empty or invalid stack:
     * pending progress is still settled before the input check.
     *
     * @param inputCount         current input stack count
     * @param pointsPerItem      pressure per consumed item (normally 1, 2 or 4)
     * @param outputCanAccept    tested with produced-so-far; true when one more output can be added
     */
    public TickResult tick(int inputCount, int pointsPerItem, IntPredicate outputCanAccept) {
        Objects.requireNonNull(outputCanAccept, "outputCanAccept");
        int remaining = Math.max(0, inputCount);
        int consumed = 0;
        int produced = 0;
        // Always settle pending production first, even with an empty or invalid input slot.
        while (this.progress >= TARGET) {
            if (!this.tryProduce(produced, outputCanAccept)) {
                return this.result(0, produced, remaining);
            }
            produced++;
            this.progress -= TARGET;
        }
        if (remaining == 0 || pointsPerItem <= 0) {
            return this.result(0, produced, remaining);
        }
        while (consumed < MAX_CONSUME_PER_TICK && remaining > 0 && this.progress < TARGET) {
            remaining--;
            consumed++;
            this.progress += pointsPerItem;
            if (this.progress >= TARGET) {
                if (!this.tryProduce(produced, outputCanAccept)) {
                    // Keep the exact surplus and stop consuming input until output/lava is available.
                    break;
                }
                produced++;
                this.progress -= TARGET;
            }
        }
        return this.result(consumed, produced, remaining);
    }

    private boolean tryProduce(int producedSoFar, IntPredicate outputCanAccept) {
        if (this.lava.get() < COST_PER_OUTPUT || !outputCanAccept.test(producedSoFar)) {
            return false;
        }
        this.lava.drain(COST_PER_OUTPUT, true);
        return true;
    }

    private TickResult result(int consumed, int produced, int remaining) {
        return new TickResult(consumed, produced, remaining, this.progress, this.lava.get());
    }
}
