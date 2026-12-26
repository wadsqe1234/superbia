package com.superbia.block;

import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * Pure server-side pressure/production state machine for a formed, catalysed cooker.
 * One tick consumes at most 16 input items, adds their pressure points, and converts every
 * completed 64-point cycle into one output while lava and output capacity allow it.
 * Mirrors the legacy BE: when production is blocked the triggering item is still consumed,
 * progress rests at 64, and no further input is consumed until the state is reloaded/reset.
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

    /** Mirrors ContainerData/save restore. Normal processing never lets active progress exceed TARGET. */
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
            return this.consumed > 0;
        }
    }

    /**
     * Processes up to one server tick. Caller supplies only when the structure is formed and the
     * ancient-debris catalyst is present. pointsPerItem must already be validated by the BE.
     *
     * @param inputCount         current input stack count
     * @param pointsPerItem      pressure per consumed item (normally 1, 2 or 4)
     * @param outputCanAccept    tested with produced-so-far; true when one more output can be added
     */
    public TickResult tick(int inputCount, int pointsPerItem, IntPredicate outputCanAccept) {
        Objects.requireNonNull(outputCanAccept, "outputCanAccept");
        int remaining = Math.max(0, inputCount);
        if (remaining == 0 || pointsPerItem <= 0) {
            return this.result(0, 0, remaining);
        }
        int consumed = 0;
        int produced = 0;
        while (consumed < MAX_CONSUME_PER_TICK && remaining > 0 && this.progress < TARGET) {
            remaining--;
            consumed++;
            this.progress += pointsPerItem;
            if (this.progress >= TARGET) {
                if (this.lava.get() >= COST_PER_OUTPUT && outputCanAccept.test(produced)) {
                    this.lava.drain(COST_PER_OUTPUT, true);
                    produced++;
                    this.progress -= TARGET;
                } else {
                    this.progress = TARGET;
                    break;
                }
            }
        }
        return this.result(consumed, produced, remaining);
    }

    private TickResult result(int consumed, int produced, int remaining) {
        return new TickResult(consumed, produced, remaining, this.progress, this.lava.get());
    }
}
