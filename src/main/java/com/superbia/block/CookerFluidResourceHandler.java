package com.superbia.block;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

/** Modern target-26 transactional fluid capability backed directly by CookerLavaStorage. */
public final class CookerFluidResourceHandler extends SnapshotJournal<Integer> implements ResourceHandler<FluidResource> {
    private static final FluidResource LAVA = FluidResource.of(Fluids.LAVA);
    private final CookerLavaStorage storage;
    private final Runnable onChanged;

    public CookerFluidResourceHandler(CookerLavaStorage storage, Runnable onChanged) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.onChanged = Objects.requireNonNull(onChanged, "onChanged");
    }

    @Override public int size() { return 1; }

    @Override
    public FluidResource getResource(int index) {
        Objects.checkIndex(index, 1);
        return this.storage.get() <= 0 ? FluidResource.EMPTY : LAVA;
    }

    @Override public long getAmountAsLong(int index) { Objects.checkIndex(index, 1); return this.storage.get(); }
    @Override public long getCapacityAsLong(int index, FluidResource resource) { Objects.checkIndex(index, 1); return CookerLavaStorage.CAPACITY; }
    @Override public boolean isValid(int index, FluidResource resource) { Objects.checkIndex(index, 1); return LAVA.equals(resource); }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, 1);
        if (amount <= 0 || !this.isValid(index, resource)) return 0;
        int inserted = Math.min(amount, CookerLavaStorage.CAPACITY - this.storage.get());
        if (inserted <= 0) return 0;
        this.updateSnapshots(transaction);
        this.storage.set(this.storage.get() + inserted);
        return inserted;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, 1);
        if (amount <= 0 || !this.isValid(index, resource)) return 0;
        int extracted = Math.min(amount, this.storage.get());
        if (extracted <= 0) return 0;
        this.updateSnapshots(transaction);
        this.storage.set(this.storage.get() - extracted);
        return extracted;
    }

    @Override protected Integer createSnapshot() { return this.storage.get(); }
    @Override protected void revertToSnapshot(Integer snapshot) { this.storage.set(snapshot); }
    @Override protected void onRootCommit(Integer originalState) {
        if (!Objects.equals(originalState, this.storage.get())) this.onChanged.run();
    }
}
