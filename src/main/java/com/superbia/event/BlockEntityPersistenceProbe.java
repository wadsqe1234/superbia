package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.BlackholeReaderBlockEntity;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.StorageFeedback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for block-entity persistence via the target
 * ValueOutput/ValueInput path: saveWithFullMetadata -> CompoundTag -> BlockEntity.loadStatic,
 * covering the reader, black-hole interface and drive array. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BlockEntityPersistenceProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/persistence-probe");
    private BlockEntityPersistenceProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        ServerLevel level = event.getServer().overworld();
        StorageManager manager = StorageManager.get(event.getServer());
        BlockPos readerPos = new BlockPos(430, 140, 430);
        BlockPos interfacePos = new BlockPos(432, 140, 430);
        BlockPos arrayPos = new BlockPos(434, 140, 430);
        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        int passed = 0;
        DriveArrayBlockEntity array = null;
        UUID driveA = null;
        UUID driveB = null;
        try {
            LOG.info("[persistence-probe] block-entity persistence smoke begin at {} {} {}",
                    readerPos, interfacePos, arrayPos);
            originals.put(readerPos, level.getBlockState(readerPos));
            originals.put(interfacePos, level.getBlockState(interfacePos));
            originals.put(arrayPos, level.getBlockState(arrayPos));

            // ---------- reader ----------
            level.setBlock(readerPos, ReaderRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(readerPos) instanceof BlackholeReaderBlockEntity reader)) {
                throw new AssertionError("reader BE not created");
            }
            UUID readerChannel = UUID.randomUUID();
            reader.setBinding(readerChannel, "persisted-reader");
            CompoundTag readerTag = reader.saveWithFullMetadata(level.registryAccess());
            BlockEntity loadedReaderRaw = BlockEntity.loadStatic(readerPos, reader.getBlockState(),
                    readerTag, level.registryAccess());
            if (!(loadedReaderRaw instanceof BlackholeReaderBlockEntity loadedReader)) {
                throw new AssertionError("reader BE did not reload from its saved tag");
            }
            passed = check(readerChannel.equals(loadedReader.boundChannel)
                            && "persisted-reader".equals(loadedReader.boundChannelName),
                    passed, "reader binding UUID and cached name survive save/load");
            CompoundTag readerTagAgain = loadedReader.saveWithFullMetadata(level.registryAccess());
            logMismatch("reader-bound", readerTag, readerTagAgain);
            passed = check(readerTag.equals(readerTagAgain), passed,
                    "reader bound tag is stable across a save/load/save round trip");

            reader.clearBinding();
            CompoundTag readerClearTag = reader.saveWithFullMetadata(level.registryAccess());
            BlockEntity loadedReaderClearRaw = BlockEntity.loadStatic(readerPos, reader.getBlockState(),
                    readerClearTag, level.registryAccess());
            if (!(loadedReaderClearRaw instanceof BlackholeReaderBlockEntity loadedReaderClear)) {
                throw new AssertionError("cleared reader BE did not reload");
            }
            passed = check(loadedReaderClear.boundChannel == null && loadedReaderClear.boundChannelName == null
                            && !readerClearTag.contains("BoundChannelMsb")
                            && !readerClearTag.contains("BoundChannelLsb")
                            && !readerClearTag.contains("BoundChannelName"),
                    passed, "reader clearBinding persists an absent binding without UUID or name keys");
            CompoundTag readerClearAgain = loadedReaderClear.saveWithFullMetadata(level.registryAccess());
            logMismatch("reader-cleared", readerClearTag, readerClearAgain);
            passed = check(readerClearTag.equals(readerClearAgain), passed,
                    "reader cleared tag is stable across a save/load/save round trip");

            // ---------- black-hole interface ----------
            level.setBlock(interfacePos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(interfacePos) instanceof BlackholeInterfaceBlockEntity iface)) {
                throw new AssertionError("interface BE not created");
            }
            iface.items.set(0, new ItemStack(Items.DIAMOND, 12));
            iface.items.set(7, new ItemStack(Items.OAK_LOG, 64));
            iface.filters.add(new ItemStack(Items.STONE));
            iface.filters.add(new ItemStack(Items.IRON_INGOT));
            iface.tagFilters.add("item:minecraft:logs");
            iface.tagFilters.add("block:minecraft:stone");
            iface.mode = BlackholeInterfaceBlockEntity.MODE_EXTRACT;
            iface.filterMode = BlackholeInterfaceBlockEntity.FILTER_WHITELIST;
            iface.autoPickup = true;
            iface.pickupRadius = 3;
            iface.boundChannel = UUID.randomUUID();
            iface.boundBy = UUID.randomUUID();
            iface.owner = UUID.randomUUID();
            iface.boundChannelName = "persisted-interface";
            iface.bumpInfoVersion();
            CompoundTag ifaceTag = iface.saveWithFullMetadata(level.registryAccess());
            BlockEntity loadedIfaceRaw = BlockEntity.loadStatic(interfacePos, iface.getBlockState(),
                    ifaceTag, level.registryAccess());
            if (!(loadedIfaceRaw instanceof BlackholeInterfaceBlockEntity loadedIface)) {
                throw new AssertionError("interface BE did not reload from its saved tag");
            }
            boolean itemsOk = loadedIface.items.size() == BlackholeInterfaceBlockEntity.SLOT_COUNT
                    && loadedIface.items.get(0).is(Items.DIAMOND)
                    && loadedIface.items.get(0).getCount() == 12
                    && loadedIface.items.get(7).is(Items.OAK_LOG)
                    && loadedIface.items.get(7).getCount() == 64;
            for (int i = 0; i < loadedIface.items.size() && itemsOk; i++) {
                if (i != 0 && i != 7 && !loadedIface.items.get(i).isEmpty()) {
                    itemsOk = false;
                }
            }
            passed = check(itemsOk, passed,
                    "interface 27-slot inventory round-trips counts and leaves untouched slots empty");
            boolean configOk = loadedIface.mode == BlackholeInterfaceBlockEntity.MODE_EXTRACT
                    && loadedIface.filterMode == BlackholeInterfaceBlockEntity.FILTER_WHITELIST
                    && loadedIface.autoPickup
                    && loadedIface.pickupRadius == 3
                    && loadedIface.filters.size() == 2
                    && loadedIface.filters.get(0).is(Items.STONE)
                    && loadedIface.filters.get(0).getCount() == 1
                    && loadedIface.filters.get(1).is(Items.IRON_INGOT)
                    && loadedIface.filters.get(1).getCount() == 1
                    && StorageInterfaceService.containsStack(loadedIface.filters, new ItemStack(Items.STONE, 3))
                    && loadedIface.tagFilters.size() == 2
                    && "item:minecraft:logs".equals(loadedIface.tagFilters.get(0))
                    && "block:minecraft:stone".equals(loadedIface.tagFilters.get(1))
                    && iface.boundChannel.equals(loadedIface.boundChannel)
                    && iface.boundBy.equals(loadedIface.boundBy)
                    && iface.owner.equals(loadedIface.owner)
                    && "persisted-interface".equals(loadedIface.boundChannelName)
                    && !loadedIface.lastBindingActive;
            passed = check(configOk, passed,
                    "interface mode, filters, pickup settings, binding UUIDs, name and transient reset round-trip");
            CompoundTag ifaceTagAgain = loadedIface.saveWithFullMetadata(level.registryAccess());
            logMismatch("interface", ifaceTag, ifaceTagAgain);
            passed = check(ifaceTag.equals(ifaceTagAgain), passed,
                    "interface tag is stable across a save/load/save round trip");

            // ---------- drive array ----------
            level.setBlock(arrayPos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(arrayPos) instanceof DriveArrayBlockEntity arrayBe)) {
                throw new AssertionError("array BE not created");
            }
            array = arrayBe;
            manager.onArrayLoaded(arrayBe);
            StorageFeedback first = StorageBayService.trySetBaySlot(arrayBe, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            StorageFeedback second = StorageBayService.trySetBaySlot(arrayBe, 3,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveA = arrayBe.drives.get(0).get(ModDataComponents.DRIVE_ID.get());
            driveB = arrayBe.drives.get(3).get(ModDataComponents.DRIVE_ID.get());
            if (first != StorageFeedback.OK || second != StorageFeedback.OK
                    || driveA == null || driveB == null || driveA.equals(driveB)) {
                throw new AssertionError("array setup failed: first=" + first + " second=" + second);
            }
            arrayBe.boundChannel = UUID.randomUUID();
            UUID arrayChannel = arrayBe.boundChannel;
            UUID arrayId = arrayBe.arrayId;
            CompoundTag arrayTag = arrayBe.saveWithFullMetadata(level.registryAccess());
            BlockEntity loadedArrayRaw = BlockEntity.loadStatic(arrayPos, arrayBe.getBlockState(),
                    arrayTag, level.registryAccess());
            if (!(loadedArrayRaw instanceof DriveArrayBlockEntity loadedArray)) {
                throw new AssertionError("array BE did not reload from its saved tag");
            }
            boolean arrayOk = arrayId.equals(loadedArray.arrayId)
                    && arrayChannel.equals(loadedArray.boundChannel)
                    && loadedArray.drives.size() == DriveArrayBlockEntity.SLOT_COUNT
                    && driveA.equals(loadedArray.drives.get(0).get(ModDataComponents.DRIVE_ID.get()))
                    && driveB.equals(loadedArray.drives.get(3).get(ModDataComponents.DRIVE_ID.get()))
                    && loadedArray.drives.get(0).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                    && loadedArray.drives.get(3).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                    && !loadedArray.initialized && !loadedArray.broken && loadedArray.placedChannel == null;
            for (int i = 0; i < loadedArray.drives.size() && arrayOk; i++) {
                if (i != 0 && i != 3 && !loadedArray.drives.get(i).isEmpty()) {
                    arrayOk = false;
                }
            }
            passed = check(arrayOk, passed,
                    "array id, bound channel and drive stacks with DRIVE_ID components round-trip; transient flags reset");
            CompoundTag arrayTagAgain = loadedArray.saveWithFullMetadata(level.registryAccess());
            logMismatch("array", arrayTag, arrayTagAgain);
            passed = check(arrayTag.equals(arrayTagAgain), passed,
                    "array tag is stable across a save/load/save round trip");

            LOG.info("[persistence-probe] block-entity persistence smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[persistence-probe] block-entity persistence smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (array != null) {
                    if (!array.broken) {
                        manager.onArrayBroken(array);
                    }
                    UUID cleanupArrayId = array.arrayId;
                    manager.data().driveMounts.values()
                            .removeIf(v -> v != null && cleanupArrayId.equals(v));
                    if (driveA != null) {
                        manager.data().drives.remove(driveA);
                    }
                    if (driveB != null) {
                        manager.data().drives.remove(driveB);
                    }
                    manager.loadedArrays().remove(cleanupArrayId, array);
                    manager.data().markDirty();
                }
                for (Map.Entry<BlockPos, BlockState> entry : originals.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), 3);
                }
                LOG.info("[persistence-probe] block-entity persistence smoke cleanup complete (restored={})",
                        originals.size());
            } catch (Throwable cleanupFailure) {
                LOG.error("[persistence-probe] block-entity persistence smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static void logMismatch(String label, CompoundTag first, CompoundTag second) {
        if (!first.equals(second)) {
            LOG.warn("[persistence-probe] {} tag mismatch saved={} resaved={}", label, first, second);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[persistence-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
