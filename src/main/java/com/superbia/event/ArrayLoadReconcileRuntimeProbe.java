package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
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
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for {@code StorageManager.onArrayLoaded}
 * reconciliation of a physical drive array against the world data, driven with real array block
 * entities at temporary positions, real drive/channel ledgers and real item drops:
 * <ul>
 *   <li>unbound load keeps a unique pre-claimed drive and refreshes wrong DRIVE_STATS, assigns an id
 *       and claim to a drive without DRIVE_ID, canonicalises a stacked drive, pops a duplicate of
 *       an already-present drive, pops a drive claimed by another array, pops a non-drive item and
 *       removes a stale claim of this array with no physical slot;</li>
 *   <li>a bound load reconciles each slot: a replaced physical drive unmounts the expected ledger
 *       entry and mounts the replacement's existing ledger, a missing expected drive unmounts and
 *       releases its claim but keeps its ledger record, the expected drive moved to another slot is
 *       remounted there, a new drive is mounted and canonicalised, a duplicate handle and a
 *       foreign-claimed drive are popped, a non-drive item is popped, and the channel totals and
 *       revision reflect exactly those merges;</li>
 *   <li>a broken array is only marked initialised without touching slots, claims or ledgers;</li>
 *   <li>a second live array carrying a copied arrayId and binding gets a fresh id, loses its local
 *       binding and has drives claimed by the original array popped, while the original array,
 *       channel and claims stay untouched.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArrayLoadReconcileRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/array-load-probe");
    private ArrayLoadReconcileRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID ownerId = UUID.nameUUIDFromBytes("superbia-array-load-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        BlockPos pos = new BlockPos(516, 140, 516);
        BlockPos pos2 = new BlockPos(530, 140, 516);
        ChunkPos chunk1 = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        ChunkPos chunk2 = new ChunkPos(pos2.getX() >> 4, pos2.getZ() >> 4);
        BlockState original1 = level.getBlockState(pos);
        BlockState original2 = level.getBlockState(pos2);
        UUID myArrayId = UUID.randomUUID();
        UUID otherArrayId = UUID.randomUUID();
        UUID idV = UUID.randomUUID();
        UUID idS = UUID.randomUUID();
        UUID idF = UUID.randomUUID();
        UUID idW = UUID.randomUUID();
        UUID idX = UUID.randomUUID();
        UUID staleId = UUID.randomUUID();
        UUID brokenArrayId = UUID.randomUUID();
        List<UUID> createdDriveIds = new ArrayList<>(List.of(idV, idS, idF, idW, idX));
        DriveArrayBlockEntity be = null;
        DriveArrayBlockEntity be2 = null;
        boolean nudged1 = false;
        boolean nudged2 = false;
        int passed = 0;
        try {
            LOG.info("[array-load-probe] array load reconcile smoke begin at {} and {}", pos, pos2);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            int stoneId = data.types.intern(new ItemStack(Items.STONE));
            data.knownNames.put(ownerId, "LoadOwner");

            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("drive array block entity not created at pos");
            }
            be = blockEntity;
            nudgeChunkVisibility(level, chunk1, FullChunkStatus.ENTITY_TICKING);
            nudged1 = true;
            level.setBlock(pos2, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos2) instanceof DriveArrayBlockEntity blockEntity2)) {
                throw new AssertionError("drive array block entity not created at pos2");
            }
            be2 = blockEntity2;
            nudgeChunkVisibility(level, chunk2, FullChunkStatus.ENTITY_TICKING);
            nudged2 = true;

            // ================= unbound load =================
            DriveLedger ledgerV = data.getOrCreateDrive(idV, null);
            ledgerV.add(diamondId, 9L);
            DriveLedger ledgerF = data.getOrCreateDrive(idF, null);
            ledgerF.add(goldId, 7L);
            data.driveMounts.put(idF, otherArrayId);
            data.driveMounts.put(staleId, myArrayId);
            data.driveMounts.put(idV, myArrayId);
            be.arrayId = myArrayId;
            be.boundChannel = null;
            ItemStack presetV = driveWithId(idV);
            presetV.set(ModDataComponents.DRIVE_STATS.get(), new DriveStats(7, 77L));
            be.drives.set(0, presetV);
            be.drives.set(1, new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            be.drives.set(2, driveWithId(idV));
            be.drives.set(3, driveWithId(idF));
            be.drives.set(4, new ItemStack(Items.STONE, 3));
            be.drives.set(5, driveWithId(idS).copyWithCount(2));
            be.initialized = false;
            discardDrops(level, pos);
            manager.onArrayLoaded(be);
            UUID idG = driveIdOf(be.drives.get(1));
            if (idG != null) createdDriveIds.add(idG);
            DriveLedger ledgerG = idG == null ? null : data.findDrive(idG);
            DriveLedger ledgerS = data.findDrive(idS);
            passed = check(be.initialized && manager.loadedArrays().get(myArrayId) == be
                            && myArrayId.equals(be.arrayId) && be.boundChannel == null
                            && idV.equals(driveIdOf(be.drives.get(0))) && be.drives.get(0).getCount() == 1
                            && statsAre(be.drives.get(0), 1, 9L)
                            && idG != null && idG != idV && idG != idF && idG != idS
                            && be.drives.get(1).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                            && myArrayId.equals(data.driveMounts.get(idG)) && ledgerG != null
                            && ledgerG.totalCount() == 0L && statsAre(be.drives.get(1), 0, 0L)
                            && idS.equals(driveIdOf(be.drives.get(5))) && be.drives.get(5).getCount() == 1
                            && myArrayId.equals(data.driveMounts.get(idS)) && ledgerS != null
                            && ledgerS.totalCount() == 0L && statsAre(be.drives.get(5), 0, 0L),
                    passed, "unbound load keeps the unique pre-claimed drive and refreshes its wrong DRIVE_STATS to (1,9), gives the id-less drive a new id/claim/ledger, and canonicalises the stacked drive to one copy with a claim");

            List<ItemEntity> unboundDrops = new ArrayList<>(dropsNear(level, pos));
            passed = check(be.drives.get(2).isEmpty() && be.drives.get(3).isEmpty() && be.drives.get(4).isEmpty()
                            && unboundDrops.size() == 3
                            && hasDrop(unboundDrops, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 1, idV)
                            && hasDrop(unboundDrops, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 1, idF)
                            && hasDrop(unboundDrops, Items.STONE, 3, null)
                            && otherArrayId.equals(data.driveMounts.get(idF))
                            && data.findDrive(idF) == ledgerF && ledgerF.get(goldId) == 7L
                            && !data.driveMounts.containsKey(staleId)
                            && myArrayId.equals(data.driveMounts.get(idV)),
                    passed, "unbound load pops exactly the duplicate drive, the foreign-claimed drive and the three stone items, leaves the foreign claim and ledger untouched, and removes the stale claim of this array");

            // ================= bind the reconciled drives =================
            ledgerG = data.findDrive(idG);
            ledgerG.add(goldId, 4L);
            ledgerS.add(stoneId, 6L);
            ChannelRecord channel = data.createChannel(channelId, "reconcile-chan", ownerId);
            StorageFeedback bind = manager.mountChannel(be, channel);
            passed = check(bind == StorageFeedback.OK
                            && myArrayId.equals(channel.boundArray) && channelId.equals(be.boundChannel)
                            && channel.ledger.driveCount() == 3 && channel.ledger.typeCount() == 3
                            && channel.ledger.totalCount() == 19L && channel.ledger.revision() == 1L
                            && channel.ledger.driveAt(0) == ledgerV && channel.ledger.driveAt(1) == ledgerG
                            && channel.ledger.driveAt(5) == ledgerS
                            && channel.ledger.getCount(diamondId) == 9L && channel.ledger.getCount(goldId) == 4L
                            && channel.ledger.getCount(stoneId) == 6L
                            && statsAre(be.drives.get(0), 1, 9L) && statsAre(be.drives.get(1), 1, 4L)
                            && statsAre(be.drives.get(5), 1, 6L),
                    passed, "mountChannel binds the reconciled array with drives V/G/S at slots 0/1/5, merging diamond 9, gold 4 and stone 6 into 19 items at revision 1");

            // ================= bound load with drifted physical slots and claims =================
            DriveLedger ledgerW = data.getOrCreateDrive(idW, null);
            ledgerW.add(diamondId, 2L);
            ledgerW.add(emeraldId, 1L);
            DriveLedger ledgerX = data.getOrCreateDrive(idX, null);
            ledgerX.add(stoneId, 5L);
            discardDrops(level, pos);
            be.drives.set(0, driveWithId(idW));
            be.drives.set(1, ItemStack.EMPTY);
            be.drives.set(2, driveWithId(idX).copyWithCount(3));
            be.drives.set(3, new ItemStack(Items.DIRT, 2));
            be.drives.set(4, driveWithId(idS));
            be.drives.set(5, driveWithId(idS).copyWithCount(2));
            be.drives.set(6, driveWithId(idF));
            be.drives.set(7, driveWithId(idV));
            long revBeforeBoundLoad = channel.ledger.revision();
            long metaBeforeBoundLoad = channel.metaRevision;
            manager.onArrayLoaded(be);
            passed = check(manager.loadedArrays().get(myArrayId) == be && be.initialized
                            && myArrayId.equals(be.arrayId) && channelId.equals(be.boundChannel)
                            && myArrayId.equals(channel.boundArray) && channel.metaRevision == metaBeforeBoundLoad
                            && idW.equals(driveIdOf(be.drives.get(0))) && be.drives.get(0).getCount() == 1
                            && be.drives.get(1).isEmpty()
                            && idX.equals(driveIdOf(be.drives.get(2))) && be.drives.get(2).getCount() == 1
                            && be.drives.get(3).isEmpty() && be.drives.get(4).isEmpty()
                            && idS.equals(driveIdOf(be.drives.get(5))) && be.drives.get(5).getCount() == 1
                            && be.drives.get(6).isEmpty()
                            && idV.equals(driveIdOf(be.drives.get(7))) && be.drives.get(7).getCount() == 1
                            && statsAre(be.drives.get(0), 2, 3L) && statsAre(be.drives.get(2), 1, 5L)
                            && statsAre(be.drives.get(5), 1, 6L) && statsAre(be.drives.get(7), 1, 9L),
                    passed, "bound load keeps the binding and leaves physical slots as W@0, X@2, S@5, V@7 with canonical single copies and refreshed DRIVE_STATS while clearing slots 1, 3, 4 and 6");

            List<ItemEntity> boundDrops = new ArrayList<>(dropsNear(level, pos));
            passed = check(boundDrops.size() == 3
                            && hasDrop(boundDrops, Items.DIRT, 2, null)
                            && hasDrop(boundDrops, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 1, idS)
                            && hasDrop(boundDrops, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 1, idF),
                    passed, "bound load pops exactly the two dirt items, the duplicate S handle from slot 4 and the foreign-claimed drive from slot 6");

            passed = check(myArrayId.equals(data.driveMounts.get(idW)) && myArrayId.equals(data.driveMounts.get(idX))
                            && myArrayId.equals(data.driveMounts.get(idS)) && myArrayId.equals(data.driveMounts.get(idV))
                            && data.driveMounts.get(idG) == null && otherArrayId.equals(data.driveMounts.get(idF))
                            && data.findDrive(idV) == ledgerV && ledgerV.get(diamondId) == 9L && ledgerV.totalCount() == 9L
                            && data.findDrive(idG) == ledgerG && ledgerG.get(goldId) == 4L && ledgerG.totalCount() == 4L
                            && data.findDrive(idW) == ledgerW && ledgerW.get(diamondId) == 2L
                            && ledgerW.get(emeraldId) == 1L && ledgerW.totalCount() == 3L
                            && data.findDrive(idX) == ledgerX && ledgerX.get(stoneId) == 5L
                            && data.findDrive(idS) == ledgerS && ledgerS.get(stoneId) == 6L,
                    passed, "after bound load W/X/S/V are claimed by this array, the missing G is released but its ledger record keeps gold 4, the removed V record still holds diamond 9 and the foreign claim is untouched");

            passed = check(channel.ledger.driveCount() == 4 && channel.ledger.typeCount() == 3
                            && channel.ledger.revision() == revBeforeBoundLoad + 5L
                            && channel.ledger.driveAt(0) == ledgerW && channel.ledger.driveAt(2) == ledgerX
                            && channel.ledger.driveAt(5) == ledgerS && channel.ledger.driveAt(7) == ledgerV
                            && channel.ledger.driveAt(1) == null && channel.ledger.driveAt(6) == null
                            && channel.ledger.getCount(diamondId) == 11L && channel.ledger.getCount(emeraldId) == 1L
                            && channel.ledger.getCount(goldId) == 0L && channel.ledger.getCount(stoneId) == 11L
                            && channel.ledger.totalCount() == 23L
                            && channel.metaRevision == metaBeforeBoundLoad
                            && channelId.equals(be.boundChannel) && myArrayId.equals(channel.boundArray),
                    passed, "the channel ledger now mounts W@0, X@2, S@5 and V@7 for 4 drives and 23 items (diamond 11, emerald 1, stone 11, gold 0) at revision +5");

            // ================= broken array is only marked initialised =================
            be2.arrayId = brokenArrayId;
            be2.broken = true;
            be2.drives.set(0, new ItemStack(Items.STONE, 2));
            be2.initialized = false;
            int drivesBeforeBroken = data.drives.size();
            int mountsBeforeBroken = data.driveMounts.size();
            manager.onArrayLoaded(be2);
            passed = check(be2.initialized && be2.broken && brokenArrayId.equals(be2.arrayId)
                            && be2.drives.get(0).is(Items.STONE) && be2.drives.get(0).getCount() == 2
                            && data.drives.size() == drivesBeforeBroken
                            && data.driveMounts.size() == mountsBeforeBroken
                            && manager.loadedArrays().get(brokenArrayId) == null,
                    passed, "a broken array is only marked initialised: its slot content is untouched and no ledger, claim or loaded-array registration is created");

            // ================= copied arrayId on a second live array =================
            discardDrops(level, pos2);
            be2.broken = false;
            be2.arrayId = myArrayId;
            be2.boundChannel = channelId;
            be2.initialized = false;
            be2.drives.set(0, ItemStack.EMPTY);
            be2.drives.set(1, driveWithId(idV));
            long channelRevBeforeCopy = channel.ledger.revision();
            int ledgerCountBeforeCopy = data.drives.size();
            manager.onArrayLoaded(be2);
            UUID newIdForCopy = be2.arrayId;
            List<ItemEntity> copyDrops = new ArrayList<>(dropsNear(level, pos2));
            passed = check(be2.initialized && newIdForCopy != null && !newIdForCopy.equals(myArrayId)
                            && !newIdForCopy.equals(brokenArrayId)
                            && be2.boundChannel == null && be2.drives.get(1).isEmpty()
                            && copyDrops.size() == 1
                            && hasDrop(copyDrops, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 1, idV)
                            && manager.loadedArrays().get(newIdForCopy) == be2
                            && manager.loadedArrays().get(myArrayId) == be
                            && channelId.equals(be.boundChannel) && myArrayId.equals(channel.boundArray)
                            && myArrayId.equals(data.driveMounts.get(idV))
                            && data.findDrive(idV) == ledgerV && ledgerV.get(diamondId) == 9L
                            && channel.ledger.revision() == channelRevBeforeCopy
                            && channel.ledger.totalCount() == 23L && channel.ledger.driveCount() == 4
                            && data.drives.size() == ledgerCountBeforeCopy,
                    passed, "a second live array with the copied arrayId and binding gets a fresh id, loses its local binding and pops the drive claimed by the original array, while the original array, channel, claim and ledger stay untouched");

            LOG.info("[array-load-probe] array load reconcile smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[array-load-probe] array load reconcile smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                discardDrops(level, pos);
                discardDrops(level, pos2);
                if (be2 != null) {
                    be2.broken = false;
                    manager.onArrayBroken(be2);
                    be2.drives.clear();
                }
                if (be != null) {
                    be.broken = false;
                    manager.onArrayBroken(be);
                }
                level.setBlock(pos, original1, 3);
                level.setBlock(pos2, original2, 3);
                data.channels.remove(channelId);
                for (UUID driveId : createdDriveIds) {
                    data.drives.remove(driveId);
                    data.driveMounts.remove(driveId);
                }
                data.driveMounts.remove(staleId);
                data.driveMounts.values().removeIf(value -> myArrayId.equals(value) || otherArrayId.equals(value)
                        || brokenArrayId.equals(value));
                if (be != null) {
                    manager.loadedArrays().remove(myArrayId, be);
                }
                if (be2 != null && be2.arrayId != null) {
                    manager.loadedArrays().remove(be2.arrayId, be2);
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                if (nudged1) {
                    nudgeChunkVisibility(level, chunk1, FullChunkStatus.INACCESSIBLE);
                }
                if (nudged2) {
                    nudgeChunkVisibility(level, chunk2, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[array-load-probe] array load reconcile smoke cleanup complete (restored1={} restored2={})",
                        level.getBlockState(pos).equals(original1), level.getBlockState(pos2).equals(original2));
            } catch (Throwable cleanupFailure) {
                LOG.error("[array-load-probe] array load reconcile smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static ItemStack driveWithId(UUID id) {
        ItemStack stack = new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
        stack.set(ModDataComponents.DRIVE_ID.get(), id);
        return stack;
    }

    private static UUID driveIdOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.get(ModDataComponents.DRIVE_ID.get());
    }

    private static boolean statsAre(ItemStack stack, int types, long total) {
        DriveStats stats = stack.get(ModDataComponents.DRIVE_STATS.get());
        return stats != null && stats.usedTypes() == types && stats.totalCount() == total;
    }

    private static List<ItemEntity> dropsNear(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3.0D), Entity::isAlive);
    }

    private static void discardDrops(ServerLevel level, BlockPos pos) {
        dropsNear(level, pos).forEach(ItemEntity::discard);
    }

    private static boolean hasDrop(List<ItemEntity> drops, Item item, int count, UUID driveId) {
        for (ItemEntity drop : drops) {
            ItemStack stack = drop.getItem();
            if (stack.is(item) && stack.getCount() == count
                    && (driveId == null ? driveIdOf(stack) == null : driveId.equals(driveIdOf(stack)))) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static void nudgeChunkVisibility(ServerLevel level, ChunkPos pos, FullChunkStatus status) {
        try {
            Field field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            PersistentEntitySectionManager<Entity> entityManager =
                    (PersistentEntitySectionManager<Entity>) field.get(level);
            entityManager.updateChunkStatus(pos, status);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot access ServerLevel.entityManager", failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[array-load-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
