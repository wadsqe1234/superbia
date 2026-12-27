package com.superbia.block;

import com.superbia.storage.StorageInterfaceService;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Target-26 item capability for the black-hole interface: a transactional view over the same 27
 * slots and the same mode/filter rules as the legacy {@code InterfaceItemHandler}. Insert mode only
 * accepts filtered items and never extracts; extract mode only extracts matching resources and never
 * inserts. Snapshots make a rolled-back transaction restore every touched slot.
 */
public final class InterfaceItemResourceHandler extends SnapshotJournal<List<ItemStack>>
        implements ResourceHandler<ItemResource> {
    private final BlackholeInterfaceBlockEntity be;

    public InterfaceItemResourceHandler(BlackholeInterfaceBlockEntity be) {
        this.be = Objects.requireNonNull(be, "be");
    }

    @Override
    public int size() {
        return BlackholeInterfaceBlockEntity.SLOT_COUNT;
    }

    @Override
    public ItemResource getResource(int index) {
        Objects.checkIndex(index, size());
        return ItemResource.of(this.be.items.get(index));
    }

    @Override
    public long getAmountAsLong(int index) {
        Objects.checkIndex(index, size());
        return this.be.items.get(index).getCount();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        Objects.checkIndex(index, size());
        if (resource.isEmpty()) {
            return BlackholeInterfaceBlockEntity.CONTAINER_STACK_LIMIT;
        }
        if (!this.isValid(index, resource)) {
            return 0;
        }
        return Math.min(BlackholeInterfaceBlockEntity.CONTAINER_STACK_LIMIT, resource.getMaxStackSize());
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        Objects.checkIndex(index, size());
        if (resource.isEmpty() || this.be.mode != BlackholeInterfaceBlockEntity.MODE_INSERT) {
            return false;
        }
        return StorageInterfaceService.passesFilter(this.be, resource.toStack(1));
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, size());
        if (amount <= 0 || resource.isEmpty() || !this.isValid(index, resource)) {
            return 0;
        }
        int offerCount = Math.min(amount, (int) this.getCapacityAsLong(index, resource));
        if (offerCount <= 0) {
            return 0;
        }
        ItemStack offered = resource.toStack(offerCount);
        this.updateSnapshots(transaction);
        ItemStack remainder = this.be.getExternalHandler().insertItem(index, offered, false);
        return offerCount - remainder.getCount();
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        Objects.checkIndex(index, size());
        if (amount <= 0 || resource.isEmpty()
                || this.be.mode != BlackholeInterfaceBlockEntity.MODE_EXTRACT
                || !resource.equals(this.getResource(index))) {
            return 0;
        }
        this.updateSnapshots(transaction);
        return this.be.getExternalHandler().extractItem(index, amount, false).getCount();
    }

    @Override
    protected List<ItemStack> createSnapshot() {
        List<ItemStack> snapshot = new ArrayList<>(size());
        for (ItemStack stack : this.be.items) {
            snapshot.add(stack.copy());
        }
        return snapshot;
    }

    @Override
    protected void revertToSnapshot(List<ItemStack> snapshot) {
        for (int i = 0; i < this.be.items.size() && i < snapshot.size(); i++) {
            this.be.items.set(i, snapshot.get(i).copy());
        }
    }

    @Override
    protected void onRootCommit(List<ItemStack> originalState) {
        if (changed(originalState, this.be.items)) {
            this.be.setChanged();
        }
    }

    private static boolean changed(List<ItemStack> original, List<ItemStack> current) {
        if (original.size() != current.size()) {
            return true;
        }
        for (int i = 0; i < original.size(); i++) {
            ItemStack a = original.get(i);
            ItemStack b = current.get(i);
            if (a.getCount() != b.getCount() || !ItemStack.isSameItemSameComponents(a, b)) {
                return true;
            }
        }
        return false;
    }
}
