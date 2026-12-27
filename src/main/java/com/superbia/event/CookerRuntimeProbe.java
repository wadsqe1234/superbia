package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.CookerCoreBlockEntity;
import com.superbia.block.CookerLavaStorage;
import com.superbia.block.CookerStructure;
import com.superbia.block.NetherPressureCoreBlockEntity;
import com.superbia.block.NetherPressureShellBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.LoggerFactory;

/** Development-only integration-server smoke probe. Never runs in production jars. */
@EventBusSubscriber(modid = Superbia.MODID)
public final class CookerRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/probe");
    private CookerRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        ServerLevel level = event.getServer().overworld();
        BlockPos core = new BlockPos(320, 120, 320);
        int passed = 0;
        try {
            LOG.info("[probe] cooker runtime smoke begin at {}", core);
            /// Build the actual 3x3x3 pattern with registered blocks.
            for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                char c = CookerStructure.charAt(dx, dy, dz);
                // blockFor is the shell-restoration mapping and intentionally returns null for the core marker.
                var patternState = (dx == 0 && dy == 0 && dz == 0)
                        ? ModBlocks.NETHER_PRESSURE_CORE.get().defaultBlockState()
                        : CookerStructure.blockFor(c);
                level.setBlock(core.offset(dx, dy, dz), patternState, 3);
            }
            passed = check(level.getBlockEntity(core) instanceof NetherPressureCoreBlockEntity, passed, "core BE created");
            var be = (NetherPressureCoreBlockEntity) level.getBlockEntity(core);
            passed = check(!be.isFormed(), passed, "starts unformed");
            passed = check(NetherPressureCoreBlockEntity.tryForm(level, core), passed, "tryForm complete structure");
            passed = check(be.isFormed(), passed, "formed flag true");
            int shells = 0;
            for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                if (level.getBlockState(core.offset(dx, dy, dz)).is(ModBlocks.NETHER_PRESSURE_SHELL.get())) shells++;
            }
            passed = check(shells == 26, passed, "26 shells placed (" + shells + ")");

            /// Seed inventory and drive the actual BE server tick, not only the pure state object.
            be.setItem(CookerCoreBlockEntity.SLOT_CATALYST, new ItemStack(ModItems.PRIDE_NETHERITE_CORE.get()));
            be.setItem(CookerCoreBlockEntity.SLOT_INPUT, new ItemStack(Items.BLACKSTONE, 16));
            FluidResource lava = FluidResource.of(Fluids.LAVA);
            var fluid = be.fluidCapability();
            try (Transaction tx = Transaction.openRoot()) {
                passed = check(fluid.insert(0, lava, 100, tx) == 100, passed, "transactional insert 100 lava");
                tx.commit();
            }
            passed = check(be.getLava() == 100, passed, "committed lava visible in storage");
            try (Transaction tx = Transaction.openRoot()) {
                passed = check(fluid.insert(0, lava, 500, tx) == 500, passed, "uncommitted insert amount");
                passed = check(be.getLava() == 600, passed, "in-transaction lava visible");
                // deliberately abort by closing without commit
            }
            passed = check(be.getLava() == 100, passed, "aborted insert rolled back");

            for (int tick = 0; tick < 4; tick++) {
                CookerCoreBlockEntity.serverTick(level, core, level.getBlockState(core), be);
            }
            passed = check(be.getItem(CookerCoreBlockEntity.SLOT_OUTPUT).is(Items.ANCIENT_DEBRIS)
                    && be.getItem(CookerCoreBlockEntity.SLOT_OUTPUT).getCount() == 1, passed, "4 real ticks produced one ancient debris");
            passed = check(be.getLava() == 0 && be.getProgress() == 0
                    && be.getItem(CookerCoreBlockEntity.SLOT_INPUT).isEmpty(), passed, "cost/progress/input consumed exactly");

            /// Capability lookups through the real level and a shell proxy.
            BlockPos shellPos = core.above();
            var itemCap = level.getCapability(Capabilities.Item.BLOCK, core, null);
            var fluidCap = level.getCapability(Capabilities.Fluid.BLOCK, shellPos, null);
            passed = check(itemCap != null && fluidCap != null, passed, "real Item.BLOCK and shell Fluid.BLOCK lookups non-null");
            if (itemCap != null) {
                passed = check(itemCap.getAmountAsLong(CookerCoreBlockEntity.SLOT_CATALYST) == 1
                        && itemCap.getAmountAsLong(CookerCoreBlockEntity.SLOT_OUTPUT) == 1, passed, "item capability reads catalyst/output counts");
            }
            if (fluidCap != null) {
                try (Transaction tx = Transaction.openRoot()) {
                    passed = check(fluidCap.insert(0, lava, 50, tx) == 50, passed, "shell fluid capability inserts through proxy");
                    tx.commit();
                }
                passed = check(be.getLava() == 50, passed, "shell insert reached core storage");
                try (Transaction tx = Transaction.openRoot()) {
                    passed = check(fluidCap.extract(0, lava, 20, tx) == 20, passed, "uncommitted shell extract amount");
                }
                passed = check(be.getLava() == 50, passed, "aborted shell extract rolled back");
            }
            var shellBe = level.getBlockEntity(shellPos);
            passed = check(shellBe instanceof NetherPressureShellBlock.NetherPressureShellBlockEntity
                    && ((NetherPressureShellBlock.NetherPressureShellBlockEntity) shellBe).getContainerSize() == 3
                    && ((NetherPressureShellBlock.NetherPressureShellBlockEntity) shellBe).getItem(CookerCoreBlockEntity.SLOT_OUTPUT).is(Items.ANCIENT_DEBRIS),
                    passed, "shell proxy container reads core inventory");

            /// Breaking a shell must unform and restore the remaining structure while retaining contents.
            level.destroyBlock(shellPos, false);
            passed = check(!be.isFormed(), passed, "breaking shell unforms core");
            passed = check(level.getBlockState(core.below()).is(ModBlocks.ARTIFICIAL_BEDROCK.get())
                    && level.getBlockState(core.offset(1, 0, 1)).is(net.minecraft.world.level.block.Blocks.NETHER_BRICKS), passed, "remaining shells restored to N/B pattern");
            var freshBe = level.getBlockEntity(core);
            for (int slot = 0; slot < CookerCoreBlockEntity.SIZE; slot++) {
                LOG.info("[probe] after unform slot={} item={} count={}", slot, be.getItem(slot), be.getItem(slot).getCount());
            }
            if (freshBe instanceof CookerCoreBlockEntity fresh) {
                LOG.info("[probe] after unform sameBe={} freshFormed={} heldFormed={} freshItems={}/{}/{}",
                        fresh == be, fresh.isFormed(), be.isFormed(), fresh.getItem(0).getCount(), fresh.getItem(1).getCount(), fresh.getItem(2).getCount());
            } else {
                LOG.info("[probe] after unform fresh lookup is {}", freshBe);
            }
            passed = check(be.getItem(CookerCoreBlockEntity.SLOT_CATALYST).getCount() == 1
                    && be.getItem(CookerCoreBlockEntity.SLOT_OUTPUT).getCount() == 1, passed, "items retained after unform");
            LOG.info("[probe] cooker runtime smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[probe] cooker runtime smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    level.setBlock(core.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
                level.getEntities((net.minecraft.world.entity.Entity) null,
                        new net.minecraft.world.phys.AABB(core).inflate(4), e -> true).forEach(e -> {
                    if (e instanceof net.minecraft.world.entity.item.ItemEntity) e.discard();
                });
                LOG.info("[probe] cooker runtime smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[probe] cooker runtime smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
