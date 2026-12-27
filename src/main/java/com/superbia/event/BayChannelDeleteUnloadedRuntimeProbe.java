package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the persistence case left open by the live
 * channel-deletion probe: the array block entity is NOT loaded when its bound channel is deleted
 * and is reconciled later by {@code StorageManager.onArrayLoaded}.
 * <ul>
 *   <li>a channel bound to an unloaded array id (own mounted drive ledger diamond 9, metaRevision 1)
 *       is removed from the table and passed to {@code onChannelDeleted}: its {@code boundArray}
 *       becomes null, its detached ledger keeps the mounted drive, and drive claims pointing at the
 *       unloaded array stay untouched;</li>
 *   <li>an array block entity that still carries the deleted channel id in {@code boundChannel}
 *       (persisted local binding), the same array id, a physical drive in slot 0 claimed by that
 *       array, plus an orphaned claim without a physical slot is later passed to
 *       {@code onArrayLoaded};</li>
 *   <li>the missing channel clears the local {@code boundChannel}, the physical drive is kept and
 *       re-claimed with refreshed DRIVE_STATS, the orphaned claim is removed, the array registers as
 *       an unbound, initialised, non-broken array, and the drive ledger is untouched;</li>
 *   <li>the recovered array can then bind a fresh owned channel, mounting the same surviving drive
 *       ledger at slot 0.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayChannelDeleteUnloadedRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-delete-unloaded-probe");
    private BayChannelDeleteUnloadedRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID ownerId = UUID.nameUUIDFromBytes("superbia-bay-delete-unloaded-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        UUID freshChannelId = UUID.randomUUID();
        UUID arrayId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        UUID orphanClaimId = UUID.randomUUID();
        BlockPos pos = new BlockPos(574, 140, 574);
        BlockState original = level.getBlockState(pos);
        DriveArrayBlockEntity be = null;
        int passed = 0;
        try {
            LOG.info("[bay-delete-unloaded-probe] bay channel delete with unloaded array smoke begin at {}", pos);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            data.knownNames.put(ownerId, "ProbeUnloaded");

            // ---------- a channel bound to an unloaded array is deleted ----------
            DriveLedger ledger = data.getOrCreateDrive(driveId, null);
            ledger.add(diamondId, 9L);
            ChannelRecord deletedChannel = data.createChannel(channelId, "deleted-chan", ownerId);
            deletedChannel.mode = AccessMode.PRIVATE;
            boolean mounted = deletedChannel.ledger.mount(0, ledger);
            deletedChannel.boundArray = arrayId;
            deletedChannel.metaRevision = 1L;
            data.driveMounts.put(driveId, arrayId);
            data.driveMounts.put(orphanClaimId, arrayId);
            boolean notLoadedYet = manager.loadedArrays().get(arrayId) == null;
            data.channels.remove(channelId);
            manager.onChannelDeleted(deletedChannel);
            passed = check(mounted && notLoadedYet && data.findChannel(channelId) == null
                            && deletedChannel.boundArray == null
                            && deletedChannel.ledger.driveCount() == 1
                            && deletedChannel.ledger.driveAt(0) == ledger
                            && deletedChannel.ledger.getCount(diamondId) == 9L && deletedChannel.ledger.revision() == 1L
                            && arrayId.equals(data.driveMounts.get(driveId))
                            && arrayId.equals(data.driveMounts.get(orphanClaimId))
                            && data.findDrive(driveId) == ledger
                            && manager.loadedArrays().get(arrayId) == null,
                    passed, "deleting a channel bound to an unloaded array clears the record's boundArray, keeps its detached ledger with the mounted 9-diamond drive, and leaves the unloaded array's drive and orphan claims untouched because no block entity is registered");

            // ---------- the array block entity loads later with the stale local binding ----------
            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("drive array block entity not created");
            }
            be = blockEntity;
            be.arrayId = arrayId;
            be.boundChannel = channelId;
            be.drives.set(0, driveWithId(driveId));
            be.initialized = false;
            long infoBefore = be.infoVersion();
            manager.onArrayLoaded(be);
            passed = check(be.initialized && !be.broken && manager.loadedArrays().get(arrayId) == be
                            && be.boundChannel == null && be.broken == false
                            && be.infoVersion() > infoBefore
                            && driveId.equals(driveIdOf(be.drives.get(0))) && be.drives.get(0).getCount() == 1
                            && statsAre(be.drives.get(0), 1, 9L)
                            && arrayId.equals(data.driveMounts.get(driveId))
                            && !data.driveMounts.containsKey(orphanClaimId)
                            && data.findDrive(driveId) == ledger && ledger.get(diamondId) == 9L
                            && ledger.totalCount() == 9L
                            && data.findChannel(channelId) == null
                            && deletedChannel.ledger.driveCount() == 1 && deletedChannel.ledger.totalCount() == 9L,
                    passed, "loading the array with the deleted channel id in boundChannel clears that stale local binding, keeps and re-claims the physical drive in slot 0 with refreshed DRIVE_STATS (1,9), removes the orphaned claim, bumps infoVersion and registers the array as unbound and initialised");

            // ---------- the recovered array binds a fresh channel ----------
            ChannelRecord fresh = data.createChannel(freshChannelId, "recover-chan", ownerId);
            fresh.mode = AccessMode.PRIVATE;
            StorageFeedback bind = manager.mountChannel(be, fresh);
            passed = check(bind == StorageFeedback.OK && arrayId.equals(fresh.boundArray)
                            && freshChannelId.equals(be.boundChannel)
                            && fresh.ledger.driveCount() == 1 && fresh.ledger.driveAt(0) == ledger
                            && fresh.ledger.typeCount() == 1 && fresh.ledger.getCount(diamondId) == 9L
                            && fresh.ledger.totalCount() == 9L && fresh.ledger.revision() == 1L
                            && fresh.metaRevision == 1L
                            && ledger.get(diamondId) == 9L && ledger.totalCount() == 9L
                            && arrayId.equals(data.driveMounts.get(driveId))
                            && data.findChannel(channelId) == null && data.findChannel(freshChannelId) == fresh
                            && deletedChannel.ledger.driveCount() == 1 && deletedChannel.ledger.totalCount() == 9L,
                    passed, "after the unloaded-array recovery the same array binds a fresh channel: the surviving drive ledger is remounted at slot 0 with diamond 9, total 9, revision 1 and metaRevision 1, while the detached deleted-channel ledger stays unchanged");

            LOG.info("[bay-delete-unloaded-probe] bay channel delete with unloaded array smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-delete-unloaded-probe] bay channel delete with unloaded array smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be != null) {
                    be.broken = false;
                    manager.onArrayBroken(be);
                }
                level.setBlock(pos, original, 3);
                data.channels.remove(channelId);
                data.channels.remove(freshChannelId);
                data.drives.remove(driveId);
                data.driveMounts.remove(driveId);
                data.driveMounts.remove(orphanClaimId);
                data.driveMounts.values().removeIf(arrayId::equals);
                manager.loadedArrays().remove(arrayId, be);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-delete-unloaded-probe] bay channel delete with unloaded array smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(original));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-delete-unloaded-probe] bay channel delete with unloaded array smoke cleanup FAILED", cleanupFailure);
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bay-delete-unloaded-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
