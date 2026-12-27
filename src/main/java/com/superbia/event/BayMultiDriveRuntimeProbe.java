package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for a multi-drive black-hole drive array, driven
 * through the production slot write paths on a real placed array block entity and real channel/drive
 * ledgers:
 * <ul>
 *   <li>three drives installed while unbound get canonical DRIVE_IDs and per-array claims;</li>
 *   <li>{@code mountChannel} mounts all of them atomically, merges shared types across drives and
 *       refreshes each physical stack's DRIVE_STATS (type count, total count);</li>
 *   <li>{@code diagnoseBaySlot} and {@code trySetBaySlot} agree on the full rejection matrix:
 *       invalid slot/null, empty incoming, non-drive item, occupied slot, the same drive id in the
 *       same slot, the same drive id copied into another empty slot, a foreign-array claim, and a
 *       broken array;</li>
 *   <li>a fourth drive mounts while bound, growing capacity to 4x2048, and a fifth after recovery;</li>
 *   <li>removing the drive in slot 0 while bound unmounts only that slot: types shared with another
 *       drive keep their remaining count, types exclusive to it become 0, the drive ledger itself
 *       keeps its counts and the claim is released; removing an empty slot is a no-op;</li>
 *   <li>re-installing the same physical stack into another slot restores its claim, merged counts and
 *       DRIVE_STATS;</li>
 *   <li>a duplicate or occupied write is rejected with no ledger, slot or claim change;</li>
 *   <li>a drive whose total would overflow the channel's long total is rejected as
 *       CAPACITY_OVERFLOW by both diagnose and write, atomically, keeping the pre-existing ledger.</li>
 * </ul>
 * No fake player, menu, payload or client code is involved. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayMultiDriveRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-multidrive-probe");
    private static final int SLOTS = DriveArrayBlockEntity.SLOT_COUNT;
    private BayMultiDriveRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID ownerId = UUID.nameUUIDFromBytes("superbia-bay-multidrive-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        BlockPos pos = new BlockPos(508, 140, 508);
        BlockState originalState = level.getBlockState(pos);
        List<UUID> createdDriveIds = new ArrayList<>();
        UUID overflowDriveId = null;
        DriveArrayBlockEntity be = null;
        int passed = 0;
        try {
            LOG.info("[bay-multidrive-probe] bay multi-drive smoke begin at {}", pos);
            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("drive array block entity not created");
            }
            be = blockEntity;
            manager.onArrayLoaded(be);
            UUID arrayId = be.arrayId;
            data.knownNames.put(ownerId, "BayOwner");
            ItemStack stackA = newDriveStack();
            ItemStack stackB = newDriveStack();
            ItemStack stackC = newDriveStack();
            StorageFeedback setA = StorageBayService.trySetBaySlot(be, 0, stackA);
            StorageFeedback setB = StorageBayService.trySetBaySlot(be, 4, stackB);
            StorageFeedback setC = StorageBayService.trySetBaySlot(be, 9, stackC);
            UUID idA = be.drives.get(0).get(ModDataComponents.DRIVE_ID.get());
            UUID idB = be.drives.get(4).get(ModDataComponents.DRIVE_ID.get());
            UUID idC = be.drives.get(9).get(ModDataComponents.DRIVE_ID.get());
            if (idA != null) createdDriveIds.add(idA);
            if (idB != null) createdDriveIds.add(idB);
            if (idC != null) createdDriveIds.add(idC);
            passed = check(be.initialized && !be.broken && arrayId != null
                            && manager.loadedArrays().get(arrayId) == be
                            && setA == StorageFeedback.OK && setB == StorageFeedback.OK
                            && setC == StorageFeedback.OK
                            && idA != null && idB != null && idC != null
                            && idA != idB && idB != idC && idA != idC
                            && be.drives.get(0).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                            && be.drives.get(4).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                            && be.drives.get(9).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                            && be.drives.get(1).isEmpty() && be.drives.get(5).isEmpty()
                            && be.drives.get(8).isEmpty()
                            && arrayId.equals(data.driveMounts.get(idA))
                            && arrayId.equals(data.driveMounts.get(idB))
                            && arrayId.equals(data.driveMounts.get(idC))
                            && data.findDrive(idA) != null && data.findDrive(idB) != null
                            && data.findDrive(idC) != null
                            && be.boundChannel == null,
                    passed, "three drives installed while unbound receive distinct ids, ledger entries and per-array claims on an initialized registered array");

            // ---------- seed the drive ledgers and mount all of them into one channel ----------
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            int stoneId = data.types.intern(new ItemStack(Items.STONE));
            data.findDrive(idA).add(diamondId, 10L);
            data.findDrive(idA).add(emeraldId, 5L);
            data.findDrive(idB).add(diamondId, 7L);
            data.findDrive(idB).add(goldId, 3L);
            data.findDrive(idC).add(stoneId, 100L);
            ChannelRecord channel = data.createChannel(channelId, "multi-bay", ownerId);
            StorageFeedback mount = manager.mountChannel(be, channel);
            passed = check(mount == StorageFeedback.OK
                            && arrayId.equals(channel.boundArray) && channelId.equals(be.boundChannel)
                            && channel.ledger.driveCount() == 3 && channel.ledger.typeCount() == 4
                            && channel.ledger.totalCount() == 125L && channel.ledger.revision() == 1L
                            && channel.ledger.driveAt(0) == data.findDrive(idA)
                            && channel.ledger.driveAt(4) == data.findDrive(idB)
                            && channel.ledger.driveAt(9) == data.findDrive(idC)
                            && channel.ledger.getCount(diamondId) == 17L
                            && channel.ledger.getCount(emeraldId) == 5L
                            && channel.ledger.getCount(goldId) == 3L
                            && channel.ledger.getCount(stoneId) == 100L
                            && statsAre(be.drives.get(0), 2, 15L)
                            && statsAre(be.drives.get(4), 2, 10L)
                            && statsAre(be.drives.get(9), 1, 100L),
                    passed, "mountChannel mounts all three drives in one revision, merges the shared diamond type to 17 across drive A and B, totals 125 and refreshes each stack's DRIVE_STATS");

            // ---------- diagnose matrix ----------
            ItemStack stoneStack = new ItemStack(Items.STONE);
            ItemStack freshStack = newDriveStack();
            ItemStack copyOfA = be.drives.get(0).copy();
            UUID foreignDriveId = UUID.randomUUID();
            UUID foreignArrayId = UUID.randomUUID();
            data.driveMounts.put(foreignDriveId, foreignArrayId);
            ItemStack foreignStack = newDriveStack();
            foreignStack.set(ModDataComponents.DRIVE_ID.get(), foreignDriveId);
            boolean diagnoseMatrixOk = StorageBayService.diagnoseBaySlot(null, 0, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.diagnoseBaySlot(be, -1, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.diagnoseBaySlot(be, SLOTS, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.diagnoseBaySlot(be, 0, ItemStack.EMPTY) == StorageFeedback.OK
                    && StorageBayService.diagnoseBaySlot(be, 1, null) == StorageFeedback.OK
                    && StorageBayService.diagnoseBaySlot(be, 1, stoneStack) == StorageFeedback.DRIVE_INVALID
                    && StorageBayService.diagnoseBaySlot(be, 0, freshStack) == StorageFeedback.DRIVE_OCCUPIED
                    && StorageBayService.diagnoseBaySlot(be, 0, copyOfA) == StorageFeedback.DRIVE_OCCUPIED
                    && StorageBayService.diagnoseBaySlot(be, 1, copyOfA) == StorageFeedback.DRIVE_DUPLICATE
                    && StorageBayService.diagnoseBaySlot(be, 1, foreignStack) == StorageFeedback.DRIVE_DUPLICATE
                    && StorageBayService.diagnoseBaySlot(be, 1, freshStack) == StorageFeedback.OK
                    && StorageBayService.diagnoseBaySlot(be, 1, newDriveStack()) == StorageFeedback.OK;
            data.driveMounts.remove(foreignDriveId, foreignArrayId);
            passed = check(diagnoseMatrixOk,
                    passed, "diagnoseBaySlot returns INVALID_REQUEST for null/invalid slots, OK for empty incoming on occupied or empty slots, DRIVE_INVALID for a non-drive, DRIVE_OCCUPIED for an occupied slot or the same drive in place, DRIVE_DUPLICATE for this array's drive copied to another slot or a foreign claim, and OK for a fresh drive");

            be.broken = true;
            StorageFeedback brokenDiagnose = StorageBayService.diagnoseBaySlot(be, 1, freshStack);
            StorageFeedback brokenWrite = StorageBayService.trySetBaySlot(be, 1, freshStack);
            be.broken = false;
            passed = check(brokenDiagnose == StorageFeedback.ARRAY_BUSY && brokenWrite == StorageFeedback.ARRAY_BUSY
                            && be.drives.get(1).isEmpty() && channel.ledger.driveCount() == 3
                            && channel.ledger.revision() == 1L && data.driveMounts.get(foreignDriveId) == null,
                    passed, "a broken array reports ARRAY_BUSY from both diagnoseBaySlot and trySetBaySlot without installing anything");

            // ---------- a fourth drive mounts while bound ----------
            StorageFeedback setD = StorageBayService.trySetBaySlot(be, 5, newDriveStack());
            UUID idD = be.drives.get(5).get(ModDataComponents.DRIVE_ID.get());
            if (idD != null) createdDriveIds.add(idD);
            passed = check(setD == StorageFeedback.OK && idD != null && idD != idA && idD != idB && idD != idC
                            && arrayId.equals(data.driveMounts.get(idD)) && data.findDrive(idD) != null
                            && channel.ledger.driveAt(5) == data.findDrive(idD)
                            && channel.ledger.driveCount() == 4 && channel.ledger.typeCapacity() == 8192
                            && channel.ledger.totalCount() == 125L && channel.ledger.revision() == 2L
                            && statsAre(be.drives.get(5), 0, 0L)
                            && statsAre(be.drives.get(0), 2, 15L),
                    passed, "a fourth fresh drive written to slot 5 while bound is claimed and mounted at the same slot, growing capacity to 8192 and advancing the ledger revision to 2");

            // ---------- removing a mounted drive while bound unmounts only that slot ----------
            long metaBeforeRemoval = channel.metaRevision;
            StorageFeedback removeA = StorageBayService.trySetBaySlot(be, 0, ItemStack.EMPTY);
            passed = check(removeA == StorageFeedback.OK && be.drives.get(0).isEmpty()
                            && data.driveMounts.get(idA) == null && arrayId.equals(data.driveMounts.get(idB))
                            && arrayId.equals(data.driveMounts.get(idC)) && arrayId.equals(data.driveMounts.get(idD))
                            && channel.ledger.driveAt(0) == null
                            && channel.ledger.driveCount() == 3 && channel.ledger.typeCount() == 3
                            && channel.ledger.getCount(diamondId) == 7L && channel.ledger.getCount(emeraldId) == 0L
                            && channel.ledger.getCount(goldId) == 3L && channel.ledger.getCount(stoneId) == 100L
                            && channel.ledger.totalCount() == 110L && channel.ledger.revision() == 3L
                            && channel.metaRevision == metaBeforeRemoval
                            && data.findDrive(idA) != null
                            && data.findDrive(idA).get(diamondId) == 10L
                            && data.findDrive(idA).get(emeraldId) == 5L
                            && data.findDrive(idA).totalCount() == 15L
                            && statsAre(be.drives.get(4), 2, 10L) && statsAre(be.drives.get(9), 1, 100L)
                            && channelId.equals(be.boundChannel) && arrayId.equals(channel.boundArray),
                    passed, "removing slot 0 while bound unmounts only drive A: shared diamond falls 17 to 7, its exclusive emerald becomes 0, the drive ledger keeps its own 10+5 counts and the claim is released");

            StorageFeedback removeEmpty = StorageBayService.trySetBaySlot(be, 0, ItemStack.EMPTY);
            passed = check(removeEmpty == StorageFeedback.OK && be.drives.get(0).isEmpty()
                            && channel.ledger.driveCount() == 3 && channel.ledger.totalCount() == 110L
                            && channel.ledger.revision() == 3L,
                    passed, "writing an empty stack into an already empty slot is an OK no-op that leaves the ledger revision unchanged");

            // ---------- re-installing the same physical drive stack into another slot ----------
            // The canonical stack was cleared from the slot on removal; rebuild it from the drive id and stats.
            ItemStack savedA = new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
            savedA.set(ModDataComponents.DRIVE_ID.get(), idA);
            savedA.set(ModDataComponents.DRIVE_STATS.get(), new DriveStats(2, 15L));
            StorageFeedback reinstallA = StorageBayService.trySetBaySlot(be, 6, savedA);
            passed = check(reinstallA == StorageFeedback.OK && channel.ledger.driveAt(6) == data.findDrive(idA)
                            && channel.ledger.driveCount() == 4 && channel.ledger.typeCount() == 4
                            && channel.ledger.getCount(diamondId) == 17L && channel.ledger.getCount(emeraldId) == 5L
                            && channel.ledger.getCount(goldId) == 3L && channel.ledger.getCount(stoneId) == 100L
                            && channel.ledger.totalCount() == 125L && channel.ledger.revision() == 4L
                            && arrayId.equals(data.driveMounts.get(idA))
                            && be.drives.get(0).isEmpty()
                            && be.drives.get(6).get(ModDataComponents.DRIVE_ID.get()).equals(idA)
                            && statsAre(be.drives.get(6), 2, 15L),
                    passed, "re-installing the same drive id into slot 6 restores its claim, remounts its ledger at the new slot and merges the counts back to diamond 17, emerald 5, total 125 at revision 4");

            // ---------- duplicate and occupied write rejections change nothing ----------
            StorageFeedback duplicateWrite = StorageBayService.trySetBaySlot(be, 2, be.drives.get(6).copy());
            StorageFeedback occupiedWrite = StorageBayService.trySetBaySlot(be, 4, newDriveStack());
            passed = check(duplicateWrite == StorageFeedback.DRIVE_DUPLICATE
                            && occupiedWrite == StorageFeedback.DRIVE_OCCUPIED
                            && be.drives.get(2).isEmpty()
                            && idB.equals(be.drives.get(4).get(ModDataComponents.DRIVE_ID.get()))
                            && channel.ledger.driveCount() == 4 && channel.ledger.totalCount() == 125L
                            && channel.ledger.revision() == 4L
                            && arrayId.equals(data.driveMounts.get(idA))
                            && arrayId.equals(data.driveMounts.get(idB))
                            && arrayId.equals(data.driveMounts.get(idC))
                            && arrayId.equals(data.driveMounts.get(idD)),
                    passed, "writing a copy of an already installed drive into slot 2 is DRIVE_DUPLICATE and writing a fresh drive onto occupied slot 4 is DRIVE_OCCUPIED, both leaving slots, claims and ledger untouched");

            // ---------- invalid trySetBaySlot arguments ----------
            long revBeforeInvalid = channel.ledger.revision();
            boolean invalidWritesOk = StorageBayService.trySetBaySlot(null, 0, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.trySetBaySlot(be, -1, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.trySetBaySlot(be, SLOTS, freshStack) == StorageFeedback.INVALID_REQUEST
                    && StorageBayService.trySetBaySlot(be, 1, stoneStack) == StorageFeedback.DRIVE_INVALID
                    && StorageBayService.trySetBaySlot(be, 1, ItemStack.EMPTY) == StorageFeedback.OK;
            passed = check(invalidWritesOk && be.drives.get(1).isEmpty() && be.broken == false
                            && be.initialized
                            && channel.ledger.driveCount() == 4 && channel.ledger.totalCount() == 125L
                            && channel.ledger.revision() == revBeforeInvalid,
                    passed, "trySetBaySlot rejects null/invalid slots with INVALID_REQUEST and a non-drive item with DRIVE_INVALID, while an empty stack on an empty slot is an OK no-op");

            // ---------- a drive whose total overflows the channel long total ----------
            overflowDriveId = UUID.randomUUID();
            ItemStack overflowStack = newDriveStack();
            overflowStack.set(ModDataComponents.DRIVE_ID.get(), overflowDriveId);
            DriveLedger overflowLedger = data.getOrCreateDrive(overflowDriveId, null);
            long hugeAdded = overflowLedger.add(stoneId, Long.MAX_VALUE - 10L);
            StorageFeedback overflowDiagnose = StorageBayService.diagnoseBaySlot(be, 3, overflowStack);
            StorageFeedback overflowWrite = StorageBayService.trySetBaySlot(be, 3, overflowStack);
            passed = check(hugeAdded == Long.MAX_VALUE - 10L && overflowLedger.totalCount() == Long.MAX_VALUE - 10L
                            && overflowDiagnose == StorageFeedback.CAPACITY_OVERFLOW
                            && overflowWrite == StorageFeedback.CAPACITY_OVERFLOW
                            && be.drives.get(3).isEmpty()
                            && data.driveMounts.get(overflowDriveId) == null
                            && channel.ledger.driveAt(3) == null
                            && channel.ledger.driveCount() == 4 && channel.ledger.totalCount() == 125L
                            && channel.ledger.revision() == revBeforeInvalid
                            && data.findDrive(overflowDriveId) == overflowLedger
                            && overflowLedger.totalCount() == Long.MAX_VALUE - 10L
                            && overflowLedger.get(stoneId) == Long.MAX_VALUE - 10L,
                    passed, "a drive holding Long.MAX_VALUE-10 items fails both diagnose and write with CAPACITY_OVERFLOW atomically: slot 3 stays empty, no claim remains, the pre-existing ledger is kept and the channel stays at 125 items and revision 4");

            // ---------- recovery: a normal drive still mounts after the failed overflow write ----------
            StorageFeedback setE = StorageBayService.trySetBaySlot(be, 3, newDriveStack());
            UUID idE = be.drives.get(3).get(ModDataComponents.DRIVE_ID.get());
            if (idE != null) createdDriveIds.add(idE);
            passed = check(setE == StorageFeedback.OK && idE != null && arrayId.equals(data.driveMounts.get(idE))
                            && channel.ledger.driveAt(3) == data.findDrive(idE)
                            && channel.ledger.driveCount() == 5 && channel.ledger.typeCapacity() == 10240
                            && channel.ledger.totalCount() == 125L && channel.ledger.revision() == 5L
                            && statsAre(be.drives.get(3), 0, 0L)
                            && be.drives.get(6).get(ModDataComponents.DRIVE_ID.get()).equals(idA),
                    passed, "after the rejected overflow write a fresh drive still mounts normally at slot 3, bringing the array to five drives, capacity 10240 and ledger revision 5");

            LOG.info("[bay-multidrive-probe] bay multi-drive smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-multidrive-probe] bay multi-drive smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be != null) {
                    be.broken = false;
                    if (be.arrayId != null) {
                        manager.onArrayBroken(be);
                    }
                }
                level.setBlock(pos, originalState, 3);
                data.channels.remove(channelId);
                for (UUID driveId : createdDriveIds) {
                    data.drives.remove(driveId);
                    data.driveMounts.remove(driveId);
                }
                if (overflowDriveId != null) {
                    data.drives.remove(overflowDriveId);
                    data.driveMounts.remove(overflowDriveId);
                }
                if (be != null && be.arrayId != null) {
                    UUID cleanupArrayId = be.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, be);
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-multidrive-probe] bay multi-drive smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(originalState));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-multidrive-probe] bay multi-drive smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static ItemStack newDriveStack() {
        return new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
    }

    private static boolean statsAre(ItemStack stack, int types, long total) {
        DriveStats stats = stack.get(ModDataComponents.DRIVE_STATS.get());
        return stats != null && stats.usedTypes() == types && stats.totalCount() == total;
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bay-multidrive-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
