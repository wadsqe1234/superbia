package com.superbia.block;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.Objects;

/**
 * NeoForge fluid capability adapter for the cooker lava tank. Target 26 deprecates the legacy
 * IFluidHandler in favour of its newer transfer API; this adapter is retained for the cooker's
 * existing pipe behaviour and delegates all amount rules to pure CookerLavaStorage.
 */
public class CookerLavaTank implements IFluidHandler {
    public static final int CAPACITY = CookerLavaStorage.CAPACITY;
    public static final int COST_PER_OUTPUT = CookerLavaStorage.COST_PER_OUTPUT;

    private final CookerLavaStorage storage;
    private final Runnable onChanged;

    public CookerLavaTank(CookerLavaStorage storage, Runnable onChanged) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.onChanged = Objects.requireNonNull(onChanged, "onChanged");
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        int amount = this.storage.get();
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.LAVA, amount);
    }

    @Override
    public int getTankCapacity(int tank) {
        return CAPACITY;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return stack.is(Fluids.LAVA);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !resource.is(Fluids.LAVA)) {
            return 0;
        }
        int accepted = this.storage.fill(resource.getAmount(), action.execute());
        if (accepted > 0 && action.execute()) {
            this.onChanged.run();
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || !resource.is(Fluids.LAVA)) {
            return FluidStack.EMPTY;
        }
        return drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        int drained = this.storage.drain(maxDrain, action.execute());
        if (drained <= 0) {
            return FluidStack.EMPTY;
        }
        if (action.execute()) {
            this.onChanged.run();
        }
        return new FluidStack(Fluids.LAVA, drained);
    }
}
