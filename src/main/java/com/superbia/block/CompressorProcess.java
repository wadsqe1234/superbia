package com.superbia.block;

/**
 * Pure accounting for the Matter Compressor's input progress and blocked outputs.
 * Input is consumed immediately; completed outputs that cannot fit in the output slot are kept
 * as pending outputs so they can be emitted when space becomes available.
 */
public final class CompressorProcess {
    public record State(int progress, long pendingOutputs) {}

    private CompressorProcess() {}

    public static State add(State state, int count, int target) {
        if (count <= 0) {
            return state;
        }
        if (target <= 0) {
            throw new IllegalArgumentException("target must be positive");
        }
        long total = (long) state.progress + count;
        long produced = total / target;
        return new State((int) (total % target), state.pendingOutputs + produced);
    }

    public static State producedOne(State state) {
        if (state.pendingOutputs <= 0) {
            return state;
        }
        return new State(state.progress, state.pendingOutputs - 1);
    }

    /** The UI shows a full bar while completed outputs are waiting for space. */
    public static int displayProgress(State state, int target) {
        return state.pendingOutputs > 0 ? target : state.progress;
    }
}
