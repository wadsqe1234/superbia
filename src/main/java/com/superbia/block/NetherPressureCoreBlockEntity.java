package com.superbia.block;

import com.superbia.menu.NetherPressureCoreMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import java.util.Optional;

/**
 * Concrete target pressure-cooker block entity. Registration supplies its BlockEntityType;
 * the containing block/type factories remain to be wired together with the port/shell blocks.
 */
public final class NetherPressureCoreBlockEntity extends CookerCoreBlockEntity {
    public static boolean restoring;

    public NetherPressureCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static NetherPressureCoreBlockEntity create(BlockPos pos, BlockState state) {
        return new NetherPressureCoreBlockEntity(com.superbia.ModBlocks.NETHER_PRESSURE_CORE_BE.get(), pos, state);
    }

    @Override
    protected AbstractContainerMenu createMenu(int windowId, Inventory inventory) {
        return new NetherPressureCoreMenu(windowId, inventory, this, this);
    }

    public static NetherPressureCoreBlockEntity findController(net.minecraft.world.level.Level level, BlockPos from) {
        if (level == null) return null;
        NetherPressureCoreBlockEntity fallback = null;
        for (BlockPos candidate : CookerStructure.candidateCores(from)) {
            if (!level.getBlockState(candidate).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())) continue;
            if (level.getBlockEntity(candidate) instanceof NetherPressureCoreBlockEntity be) {
                if (be.isFormed()) return be;
                fallback = be;
            }
        }
        return fallback;
    }

    public static Optional<NetherPressureCoreBlockEntity> controllerOfShell(ServerLevel level, BlockPos pos) {
        NetherPressureCoreBlockEntity be = findController(level, pos);
        return be != null && be.isFormed() ? Optional.of(be) : Optional.empty();
    }

    public static boolean tryForm(ServerLevel level, BlockPos core) {
        if (!level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())) return false;
        if (!(level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be)) return false;
        if (be.isFormed()) return true;
        if (!CookerStructure.isComplete(level, core)) return false;
        for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dy == 0 && dz == 0) continue;
            level.setBlock(core.offset(dx, dy, dz), com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get().defaultBlockState(), 3);
        }
        level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, true), 3);
        be.setFormed(true);
        return true;
    }

    private static void restoreAll(ServerLevel level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dy == 0 && dz == 0) continue;
            BlockPos pos = core.offset(dx, dy, dz);
            if (level.getBlockState(pos).is(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get())
                    || level.getBlockState(pos).is(com.superbia.ModBlocks.NETHER_PRESSURE_PORT.get())) {
                BlockState original = CookerStructure.blockFor(CookerStructure.charAt(dx, dy, dz));
                if (original != null) level.setBlock(pos, original, 3);
            }
        }
    }

    private static boolean structurallyIntact(ServerLevel level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            char c = CookerStructure.charAt(dx, dy, dz);
            if (c == 'C') continue;
            BlockPos pos = core.offset(dx, dy, dz);
            BlockState actual = level.getBlockState(pos);
            if (actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_SHELL.get())
                    || actual.is(com.superbia.ModBlocks.NETHER_PRESSURE_PORT.get())) continue;
            BlockState expected = CookerStructure.blockFor(c);
            if (expected == null || !actual.is(expected.getBlock())) return false;
        }
        return true;
    }

    public static void unformFromBreak(ServerLevel level, BlockPos core) {
        if (restoring) return;
        restoring = true;
        try {
            restoreAll(level, core);
            if (level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())
                    && level.getBlockState(core).getValue(NetherPressureCoreBlock.FORMED)) {
                level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, false), 3);
            }
        } finally { restoring = false; }
        if (level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be) be.setFormed(false);
    }

    public static void unform(ServerLevel level, BlockPos core) {
        if (restoring) return;
        restoring = true;
        try {
            restoreAll(level, core);
            if (level.getBlockState(core).is(com.superbia.ModBlocks.NETHER_PRESSURE_CORE.get())
                    && level.getBlockState(core).getValue(NetherPressureCoreBlock.FORMED)) {
                level.setBlock(core, level.getBlockState(core).setValue(NetherPressureCoreBlock.FORMED, false), 3);
            }
        } finally { restoring = false; }
        if (level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity be) be.setFormed(false);
    }

    public static void unformFromPort(ServerLevel level, BlockPos portPos) {
        if (restoring) return;
        NetherPressureCoreBlockEntity controller = findController(level, portPos);
        if (controller != null && controller.isFormed()) unform(level, controller.getBlockPos());
    }

    /** Periodic integrity check; breaking any shell restores the remaining structure and preserves contents. */
    public static boolean validateStructure(ServerLevel level, BlockPos core) {
        if (structurallyIntact(level, core)) return true;
        unformFromBreak(level, core);
        return false;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, NetherPressureCoreBlockEntity be) {
        if (!be.isFormed() || level.getRandom().nextInt(3) != 0) return;
        var random = level.getRandom();
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.6;
        double y = pos.getY() + random.nextDouble() * 2.6 - 1.0;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 2.6;
        if (random.nextInt(3) == 0) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA, x, y, z, 0.0, 0.0, 0.0);
        } else {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z,
                    0.0, 0.02 + random.nextDouble() * 0.02, 0.0);
        }
    }
}
