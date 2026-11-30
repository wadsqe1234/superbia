package com.superbia.block;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.minecraft.world.level.material.Fluids;

/**
 * 「下界高压锅」的岩浆罐：**只接受岩浆**，容量 16000 mB（16 桶）。
 *
 * <p>作为流体能力暴露给外部管道（侧面/顶部输入），也支持内部生产消耗。</p>
 */
public class CookerLavaTank implements IFluidHandler {
    /** 最大储量：16000 mB = 16 桶。 */
    public static final int CAPACITY = 16000;
    /** 每次成功产出一个产物的消耗：1000 mB = 1 桶。 */
    public static final int COST_PER_OUTPUT = 1000;

    private final NetherPressureCoreBlockEntity be;

    public CookerLavaTank(NetherPressureCoreBlockEntity be) {
        this.be = be;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        int amount = be.getLava();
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
        int space = CAPACITY - be.getLava();
        int accepted = Math.min(space, resource.getAmount());
        if (accepted > 0 && action.execute()) {
            be.setLava(be.getLava() + accepted);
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
        int available = be.getLava();
        int drained = Math.min(available, maxDrain);
        if (drained <= 0) {
            return FluidStack.EMPTY;
        }
        if (action.execute()) {
            be.setLava(available - drained);
        }
        return new FluidStack(Fluids.LAVA, drained);
    }
}
