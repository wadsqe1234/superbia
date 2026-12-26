package com.superbia.block;

/** Pure lava amount state for the nether pressure cooker; no Level or capability dependencies. */
public final class CookerLavaStorage {
    /** Maximum lava stored: 16000 mB = 16 buckets. */
    public static final int CAPACITY = 16000;
    /** Lava consumed for one successful recipe output. */
    public static final int COST_PER_OUTPUT = 100;

    private int lava;

    public int get() {
        return this.lava;
    }

    public void set(int value) {
        this.lava = Math.max(0, Math.min(CAPACITY, value));
    }

    /** Accepts up to maxAmount mB of lava, returning the actually accepted amount. */
    public int fill(int maxAmount, boolean execute) {
        int accepted = Math.max(0, Math.min(CAPACITY - this.lava, maxAmount));
        if (execute && accepted > 0) {
            this.lava += accepted;
        }
        return accepted;
    }

    /** Drains up to maxAmount mB of lava, returning the actually drained amount. */
    public int drain(int maxAmount, boolean execute) {
        int drained = Math.max(0, Math.min(this.lava, maxAmount));
        if (execute && drained > 0) {
            this.lava -= drained;
        }
        return drained;
    }
}
