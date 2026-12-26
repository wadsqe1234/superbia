package com.superbia.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Target-API core for the nether pressure cooker. Concrete registered subclasses only supply
 * their menu factory/type; item pressure, tank, production, sync and persistence live here.
 */
public abstract class CookerCoreBlockEntity extends BaseContainerBlockEntity implements ContainerData {
    public static final int SLOT_CATALYST = 0;
    public static final int SLOT_INPUT = 1;
    public static final int SLOT_OUTPUT = 2;
    public static final int SIZE = 3;
    public static final int TARGET = CookerProcessingState.TARGET;
    private static final int[] SLOTS_TOP = {SLOT_CATALYST, SLOT_INPUT};
    private static final int[] SLOTS_BOTTOM = {SLOT_OUTPUT};
    private static final int[] SLOTS_SIDE = {SLOT_CATALYST, SLOT_INPUT};

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final CookerLavaStorage lavaStorage = new CookerLavaStorage();
    private final CookerProcessingState processing = new CookerProcessingState(this.lavaStorage);
    private final CookerLavaTank lavaTank = new CookerLavaTank(this.lavaStorage, this::setChanged);
    private final CookerFluidResourceHandler fluidCapability = new CookerFluidResourceHandler(this.lavaStorage, this::setChanged);
    private boolean formed;

    protected CookerCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.formed = state.hasProperty(NetherPressureCoreBlock.FORMED) && state.getValue(NetherPressureCoreBlock.FORMED);
    }

    public boolean isFormed() { return this.formed; }
    public void setFormed(boolean value) { if (this.formed != value) { this.formed = value; this.setChanged(); } }
    public int getLava() { return this.processing.getLava(); }
    public CookerLavaStorage lavaStorage() { return this.lavaStorage; }
    public CookerLavaTank lavaTank() { return this.lavaTank; }
    public CookerFluidResourceHandler fluidCapability() { return this.fluidCapability; }
    public int getProgress() { return this.processing.getProgress(); }
    public void setProgress(int value) { this.processing.setProgress(value); this.setChanged(); }

    public static int pointsOf(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        if (stack.is(Items.NETHERRACK)) return 1;
        if (stack.is(Items.BASALT) || stack.is(Items.SMOOTH_BASALT)) return 2;
        if (stack.is(Items.BLACKSTONE)) return 4;
        return 0;
    }

    public boolean hasCatalyst() {
        return this.items.get(SLOT_CATALYST).is(com.superbia.ModItems.PRIDE_NETHERITE_CORE.get());
    }

    @Override public int getContainerSize() { return SIZE; }
    @Override protected NonNullList<ItemStack> getItems() { return this.items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override protected Component getDefaultName() { return Component.translatable("container.superbia.nether_pressure_core"); }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_CATALYST -> stack.is(com.superbia.ModItems.PRIDE_NETHERITE_CORE.get());
            case SLOT_INPUT -> pointsOf(stack) > 0;
            default -> false;
        };
    }

    private static boolean outputCanAccept(ItemStack output, int producedSoFar) {
        int existing = output.isEmpty() ? 0 : output.getCount();
        int max = output.isEmpty() ? new ItemStack(Items.ANCIENT_DEBRIS).getMaxStackSize() : output.getMaxStackSize();
        return (output.isEmpty() || (output.is(Items.ANCIENT_DEBRIS) && existing < max)) && existing + producedSoFar < max;
    }

    /** Server tick adapter: raw item stacks/catalyst/formed guards around pure pressure state. */
    public static CookerProcessingState.TickResult serverTick(Level level, BlockPos pos, BlockState state, CookerCoreBlockEntity be) {
        if (!be.formed) return noChange(be);
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel && serverLevel.getGameTime() % 20L == 0L
                && !NetherPressureCoreBlockEntity.validateStructure(serverLevel, pos)) return noChange(be);
        if (!be.hasCatalyst()) return noChange(be);
        ItemStack input = be.items.get(SLOT_INPUT);
        int points = pointsOf(input);
        if (points <= 0) return noChange(be);
        CookerProcessingState.TickResult result = be.processing.tick(input.getCount(), points,
                produced -> outputCanAccept(be.items.get(SLOT_OUTPUT), produced));
        if (result.consumed() > 0) {
            input.shrink(result.consumed());
            if (input.isEmpty()) be.items.set(SLOT_INPUT, ItemStack.EMPTY);
        }
        if (result.produced() > 0) {
            ItemStack output = be.items.get(SLOT_OUTPUT);
            if (output.isEmpty()) be.items.set(SLOT_OUTPUT, new ItemStack(Items.ANCIENT_DEBRIS, result.produced()));
            else output.grow(result.produced());
        }
        if (result.changed()) {
            be.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
        return result;
    }

    private static CookerProcessingState.TickResult noChange(CookerCoreBlockEntity be) {
        ItemStack input = be.items.get(SLOT_INPUT);
        return new CookerProcessingState.TickResult(0, 0, input.getCount(), be.getProgress(), be.getLava());
    }

    // ContainerData: progress, catalyst present, formed, lava amount.
    @Override public int getCount() { return 4; }
    @Override public int get(int index) {
        return switch (index) {
            case 0 -> this.processing.getProgress();
            case 1 -> this.hasCatalyst() ? 1 : 0;
            case 2 -> this.formed ? 1 : 0;
            default -> this.lavaStorage.get();
        };
    }
    @Override public void set(int index, int value) {
        if (index == 0) this.processing.setProgress(value);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
        output.putInt("Pressure", this.processing.getProgress());
        output.putBoolean("Formed", this.formed);
        output.putInt("Lava", this.lavaStorage.get());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
        this.processing.setProgress(input.getIntOr("Pressure", 0));
        this.formed = input.getBooleanOr("Formed", false);
        this.lavaStorage.set(input.getIntOr("Lava", 0));
    }

    public int[] getSlotsForSide(Direction side) {
        if (side == null) return SLOTS_SIDE;
        return switch (side) {
            case UP -> SLOTS_TOP;
            case DOWN -> SLOTS_BOTTOM;
            default -> SLOTS_SIDE;
        };
    }
}
