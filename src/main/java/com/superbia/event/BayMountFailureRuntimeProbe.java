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
 * Development-only integration-server smoke probe for the rejection matrix of
 * {@code StorageManager.mountChannel} on real placed array block entities and real channel/drive
 * ledgers, complementing {@code BayMultiDriveRuntimeProbe}:
 * <ul>
 *   <li>a broken array reports ARRAY_BUSY;</li>
 *   <li>a stale local boundChannel and a channel already bound to another array both report
 *       ALREADY_BOUND without touching the other side;</li>
 *   <li>a physical drive without DRIVE_ID, a drive claimed by another array and a drive with no
 *       claim at all are rejected as DRIVE_INVALID;</li>
 *   <li>the same drive id present in two physical slots is rejected as DRIVE_DUPLICATE;</li>
 *   <li>one valid drive together with one invalid slot fails atomically (nothing bound, mounted,
 *       claimed or refreshed), and fixing the invalid slot lets the same call succeed and mount
 *       the valid drive with a single ledger and meta revision bump;</li>
 *   <li>a channel whose own ledger total would overflow when adding the array's drives is rejected
 *       as CAPACITY_OVERFLOW atomically, keeping its own drive and ledger intact.</li>
 * </ul>
 * No fake player, menu, payload or client code is involved. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayMountFailureRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-mount-failure-probe");
    private BayMountFailureRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID ownerId = UUID.nameUUIDFromBytes("superbia-bay-mount-failure-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        UUID overflowChannelId = UUID.randomUUID();
        BlockPos posA = new BlockPos(520, 140, 520);
        BlockPos posB = new BlockPos(522, 140, 520);
        BlockState originalA = level.getBlockState(posA);
        BlockState originalB = level.getBlockState(posB);
        UUID idA = UUID.randomUUID();
        UUID idA2 = UUID.randomUUID();
        UUID idD = UUID.randomUUID();
        UUID idF = UUID.randomUUID();
        UUID idU = UUID.randomUUID();
        UUID hugeId = UUID.randomUUID();
        UUID otherArrayId = UUID.randomUUID();
        List<UUID> createdDriveIds = new ArrayList<>(List.of(idA, idA2, idF, hugeId));
        DriveArrayBlockEntity be = null;
        DriveArrayBlockEntity be3 = null;
        int passed = 0;
        try {
            LOG.info("[bay-mount-failure-probe] bay mount failure smoke begin at {} and {}", posA, posB);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            int stoneId = data.types.intern(new ItemStack(Items.STONE));
            data.knownNames.put(ownerId, "FailOwner");

            level.setBlock(posA, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(posA) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("array A block entity not created");
            }
            be = blockEntity;
            manager.onArrayLoaded(be);
            level.setBlock(posB, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(posB) instanceof DriveArrayBlockEntity blockEntity3)) {
                throw new AssertionError("array B block entity not created");
            }
            be3 = blockEntity3;
            manager.onArrayLoaded(be3);
            ChannelRecord channel = data.createChannel(channelId, "mount-fail-chan", ownerId);
            passed = check(be.initialized && !be.broken && manager.loadedArrays().get(be.arrayId) == be
                            && be3.initialized && !be3.broken && manager.loadedArrays().get(be3.arrayId) == be3
                            && be.arrayId != null && be3.arrayId != null && !be.arrayId.equals(be3.arrayId)
                            && channel.ledger.driveCount() == 0 && channel.ledger.totalCount() == 0L
                            && channel.ledger.revision() == 0L && channel.metaRevision == 0L
                            && channel.boundArray == null && be.boundChannel == null && be3.boundChannel == null,
                    passed, "two fresh arrays are initialised and registered with distinct ids and an empty unbound channel ledger at revision 0");

            // ---------- broken array ----------
            be.broken = true;
            StorageFeedback broken = manager.mountChannel(be, channel);
            be.broken = false;
            passed = check(broken == StorageFeedback.ARRAY_BUSY
                            && be.boundChannel == null && channel.boundArray == null
                            && channel.ledger.driveCount() == 0 && channel.ledger.revision() == 0L,
                    passed, "mountChannel on a broken array reports ARRAY_BUSY and binds nothing");

            // ---------- stale local binding / channel already bound elsewhere ----------
            UUID staleLocal = UUID.randomUUID();
            be.boundChannel = staleLocal;
            StorageFeedback localBound = manager.mountChannel(be, channel);
            boolean localUnchanged = staleLocal.equals(be.boundChannel) && channel.boundArray == null;
            be.boundChannel = null;
            channel.boundArray = otherArrayId;
            StorageFeedback channelBound = manager.mountChannel(be, channel);
            boolean channelUnchanged = otherArrayId.equals(channel.boundArray) && be.boundChannel == null;
            channel.boundArray = null;
            passed = check(localBound == StorageFeedback.ALREADY_BOUND && localUnchanged
                            && channelBound == StorageFeedback.ALREADY_BOUND && channelUnchanged
                            && channel.ledger.driveCount() == 0 && channel.ledger.revision() == 0L,
                    passed, "a stale local boundChannel and a channel already bound to another array both report ALREADY_BOUND without touching the other side or the ledger");

            // ---------- physical drives that fail the id/claim pre-check ----------
            DriveLedger ledgerF = data.getOrCreateDrive(idF, null);
            ledgerF.add(goldId, 7L);
            data.driveMounts.put(idF, otherArrayId);
            be.drives.set(0, new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            StorageFeedback noId = manager.mountChannel(be, channel);
            boolean noIdIntact = be.drives.get(0).is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                    && be.drives.get(0).get(ModDataComponents.DRIVE_ID.get()) == null;
            be.drives.set(0, driveWithId(idF));
            StorageFeedback foreign = manager.mountChannel(be, channel);
            boolean foreignIntact = otherArrayId.equals(data.driveMounts.get(idF))
                    && data.findDrive(idF) == ledgerF && ledgerF.get(goldId) == 7L;
            be.drives.set(0, driveWithId(idU));
            StorageFeedback unclaimed = manager.mountChannel(be, channel);
            boolean unclaimedIntact = !data.driveMounts.containsKey(idU) && data.findDrive(idU) == null;
            be.drives.set(0, ItemStack.EMPTY);
            passed = check(noId == StorageFeedback.DRIVE_INVALID && noIdIntact
                            && foreign == StorageFeedback.DRIVE_INVALID && foreignIntact
                            && unclaimed == StorageFeedback.DRIVE_INVALID && unclaimedIntact
                            && be.boundChannel == null && channel.boundArray == null
                            && channel.ledger.driveCount() == 0 && channel.ledger.revision() == 0L,
                    passed, "a drive without DRIVE_ID, a drive claimed by another array and an unclaimed drive id are all rejected as DRIVE_INVALID with slots, claims and ledgers unchanged");

            // ---------- duplicate drive id in two physical slots ----------
            data.driveMounts.put(idD, be.arrayId);
            be.drives.set(1, driveWithId(idD));
            be.drives.set(2, driveWithId(idD));
            StorageFeedback duplicate = manager.mountChannel(be, channel);
            boolean duplicateIntact = be.arrayId.equals(data.driveMounts.get(idD))
                    && idD.equals(driveIdOf(be.drives.get(1))) && idD.equals(driveIdOf(be.drives.get(2)));
            be.drives.set(1, ItemStack.EMPTY);
            be.drives.set(2, ItemStack.EMPTY);
            passed = check(duplicate == StorageFeedback.DRIVE_DUPLICATE && duplicateIntact
                            && be.boundChannel == null && channel.boundArray == null
                            && channel.ledger.driveCount() == 0 && channel.ledger.revision() == 0L,
                    passed, "the same drive id present in two physical slots is rejected as DRIVE_DUPLICATE with both stacks, the claim, the binding and the ledger untouched");

            // ---------- all-or-nothing with one valid and one invalid slot, then recovery ----------
            DriveLedger ledgerA = data.getOrCreateDrive(idA, null);
            ledgerA.add(diamondId, 9L);
            data.driveMounts.put(idA, be.arrayId);
            be.drives.set(0, driveWithId(idA));
            be.drives.set(4, new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            long revBeforeMixed = channel.ledger.revision();
            long metaBeforeMixed = channel.metaRevision;
            StorageFeedback mixed = manager.mountChannel(be, channel);
            boolean mixedAtomic = be.boundChannel == null && channel.boundArray == null
                    && channel.ledger.driveCount() == 0 && channel.ledger.driveAt(0) == null
                    && channel.ledger.totalCount() == 0L
                    && channel.ledger.revision() == revBeforeMixed && channel.metaRevision == metaBeforeMixed
                    && be.arrayId.equals(data.driveMounts.get(idA))
                    && idA.equals(driveIdOf(be.drives.get(0)))
                    && be.drives.get(4).get(ModDataComponents.DRIVE_ID.get()) == null;
            be.drives.set(4, ItemStack.EMPTY);
            StorageFeedback recovered = manager.mountChannel(be, channel);
            passed = check(mixed == StorageFeedback.DRIVE_INVALID && mixedAtomic
                            && recovered == StorageFeedback.OK
                            && be.boundChannel.equals(channelId) && channel.boundArray.equals(be.arrayId)
                            && channel.ledger.driveCount() == 1 && channel.ledger.driveAt(0) == ledgerA
                            && channel.ledger.typeCount() == 1 && channel.ledger.getCount(diamondId) == 9L
                            && channel.ledger.totalCount() == 9L
                            && channel.ledger.revision() == revBeforeMixed + 1L
                            && channel.metaRevision == metaBeforeMixed + 1L,
                    passed, "a valid drive plus an id-less drive fails atomically with DRIVE_INVALID (nothing bound, mounted, claimed or bumped); removing the invalid slot lets the same call succeed and mount drive A with diamond 9, one ledger revision and one meta revision bump");

            // ---------- CAPACITY_OVERFLOW from the channel's own already-mounted drive ----------
            ChannelRecord overflowChannel = data.createChannel(overflowChannelId, "overflow-chan", ownerId);
            DriveLedger hugeLedger = data.getOrCreateDrive(hugeId, null);
            long hugeAdded = hugeLedger.add(stoneId, Long.MAX_VALUE - 5L);
            // The channel's own drive sits in slot 5 so the array's slot-0 drive does not collide with an occupied ledger slot.
            boolean hugeMounted = overflowChannel.ledger.mount(5, hugeLedger);
            DriveLedger ledgerA2 = data.getOrCreateDrive(idA2, null);
            ledgerA2.add(diamondId, 9L);
            data.driveMounts.put(idA2, be3.arrayId);
            be3.drives.set(0, driveWithId(idA2));
            StorageFeedback overflow = manager.mountChannel(be3, overflowChannel);
            passed = check(hugeAdded == Long.MAX_VALUE - 5L && hugeMounted
                            && overflowChannel.ledger.driveCount() == 1
                            && overflowChannel.ledger.getCount(stoneId) == Long.MAX_VALUE - 5L
                            && overflowChannel.ledger.totalCount() == Long.MAX_VALUE - 5L
                            && overflowChannel.ledger.revision() == 1L
                            && overflow == StorageFeedback.CAPACITY_OVERFLOW
                            && be3.boundChannel == null && overflowChannel.boundArray == null
                            && overflowChannel.ledger.driveCount() == 1 && overflowChannel.ledger.driveAt(5) == hugeLedger
                            && overflowChannel.ledger.driveAt(0) == null
                            && overflowChannel.ledger.totalCount() == Long.MAX_VALUE - 5L
                            && overflowChannel.ledger.revision() == 1L
                            && overflowChannel.metaRevision == 0L
                            && be3.arrayId.equals(data.driveMounts.get(idA2))
                            && idA2.equals(driveIdOf(be3.drives.get(0)))
                            && data.findDrive(idA2) == ledgerA2 && ledgerA2.totalCount() == 9L && ledgerA2.get(diamondId) == 9L,
                    passed, "a channel whose own mounted drive holds Long.MAX_VALUE-5 stone rejects adding the array's 9-item drive as CAPACITY_OVERFLOW atomically: no binding, no second mount, revision 1 and metaRevision 0 stay, and the array's drive keeps its slot, claim and ledger");

            LOG.info("[bay-mount-failure-probe] bay mount failure smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-mount-failure-probe] bay mount failure smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be3 != null) {
                    be3.broken = false;
                    manager.onArrayBroken(be3);
                }
                if (be != null) {
                    be.broken = false;
                    manager.onArrayBroken(be);
                }
                level.setBlock(posA, originalA, 3);
                level.setBlock(posB, originalB, 3);
                data.channels.remove(channelId);
                data.channels.remove(overflowChannelId);
                for (UUID driveId : createdDriveIds) {
                    data.drives.remove(driveId);
                    data.driveMounts.remove(driveId);
                }
                data.driveMounts.remove(idD);
                data.driveMounts.remove(idU);
                data.driveMounts.values().removeIf(otherArrayId::equals);
                if (be != null && be.arrayId != null) {
                    UUID cleanupArrayId = be.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, be);
                }
                if (be3 != null && be3.arrayId != null) {
                    UUID cleanupArrayId = be3.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, be3);
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-mount-failure-probe] bay mount failure smoke cleanup complete (restoredA={} restoredB={})",
                        level.getBlockState(posA).equals(originalA), level.getBlockState(posB).equals(originalB));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-mount-failure-probe] bay mount failure smoke cleanup FAILED", cleanupFailure);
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bay-mount-failure-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
