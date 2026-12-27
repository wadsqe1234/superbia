package com.superbia.storage;

import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.menu.DriveArrayMenu;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.core.StorageRules;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.StorageCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Drive array bay service: opening info, channel create/bind/unbind and the single write entry for
 * the ten drive slots ({@link #trySetBaySlot}). Server main thread only.
 *
 * <p>Target-26 adaptation: {@code ServerPlayer#serverLevel} calls became {@code player.level()}
 * (which is covariant on target {@code ServerPlayer} and still yields a {@code ServerLevel}); the
 * logic is otherwise identical to the upstream line.</p>
 */
public final class StorageBayService {
    private StorageBayService() {}

    public static final UUID ZERO_UUID = new UUID(0L, 0L);

    // ------------------------------------------------------------------ bay info

    public static void sendBayInfo(ServerPlayer player, DriveArrayBlockEntity be) {
        if (player == null || be == null) {
            return;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        manager.sendTo(player, buildBayInfo(player, be));
    }

    public static BayInfoPayload buildBayInfo(ServerPlayer viewer, DriveArrayBlockEntity be) {
        StorageManager manager = StorageManager.get(viewer.level().getServer());
        SuperbiaStorageData data = manager.data();
        ChannelRecord channel = be.boundChannel == null ? null : data.findChannel(be.boundChannel);
        if (channel != null && !be.arrayId.equals(channel.boundArray)) {
            // Stale local binding: present the array as unbound until reconciliation clears it.
            channel = null;
        }
        long pos = be.getBlockPos().asLong();
        if (channel == null) {
            List<ChannelSummary> bindable = new ArrayList<>();
            for (ChannelRecord candidate : data.channels.values()) {
                if (candidate.boundArray == null && candidate.owner.equals(viewer.getUUID())) {
                    bindable.add(summarize(manager, candidate, viewer.getUUID()));
                    if (bindable.size() >= StorageCodecs.MAX_CHANNEL_SUMMARIES) {
                        break;
                    }
                }
            }
            return new BayInfoPayload(pos, false, ZERO_UUID, "", "", false, false, 0, 0, 0, 0L, bindable);
        }
        boolean owner = StorageRules.canManage(channel.owner, viewer.getUUID());
        return new BayInfoPayload(
                pos,
                true,
                channel.id,
                channel.name,
                manager.resolveName(channel.owner),
                owner,
                channel.isPublic(),
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity(),
                channel.ledger.typeCount(),
                channel.ledger.totalCount(),
                List.of());
    }

    private static ChannelSummary summarize(StorageManager manager, ChannelRecord channel, UUID viewerId) {
        return new ChannelSummary(
                channel.id,
                channel.name,
                channel.owner,
                manager.resolveName(channel.owner),
                channel.isPublic(),
                StorageRules.canManage(channel.owner, viewerId),
                channel.boundArray != null,
                channel.ledger.driveCount(),
                channel.ledger.typeCapacity(),
                channel.ledger.typeCount(),
                channel.ledger.totalCount());
    }

    // ------------------------------------------------------------------ permissions

    /** Unbound arrays may be modified by anyone with physical access; bound arrays only by the channel owner. */
    public static boolean canModifyDrives(ServerPlayer player, DriveArrayBlockEntity be) {
        if (player == null || be == null || be.broken) {
            return false;
        }
        if (be.boundChannel == null) {
            return true;
        }
        Level level = be.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        SuperbiaStorageData data = StorageManager.get(serverLevel.getServer()).data();
        ChannelRecord channel = data.findChannel(be.boundChannel);
        if (channel == null || !be.arrayId.equals(channel.boundArray)) {
            return true;
        }
        return StorageRules.canManage(channel.owner, player.getUUID());
    }

    /**
     * Returns the channel this array is validly bound to, or {@code null} when it is unbound (or the
     * local binding is stale because the channel was removed or now belongs to another array).
     */
    @Nullable
    private static ChannelRecord boundChannelOf(SuperbiaStorageData data, DriveArrayBlockEntity be) {
        if (be.boundChannel == null) {
            return null;
        }
        ChannelRecord channel = data.findChannel(be.boundChannel);
        if (channel == null || !be.arrayId.equals(channel.boundArray)) {
            return null;
        }
        return channel;
    }

    private static boolean channelHasDrive(ChannelLedger ledger, UUID driveId) {
        for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
            DriveLedger mounted = ledger.driveAt(s);
            if (mounted != null && mounted.id().equals(driveId)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ C2S handlers

    @Nullable
    private static DriveArrayBlockEntity bayFromMenu(ServerPlayer player, long blockPos) {
        if (!(player.containerMenu instanceof DriveArrayMenu menu)) {
            return null;
        }
        if (!menu.pos().equals(BlockPos.of(blockPos))) {
            return null;
        }
        DriveArrayBlockEntity be = menu.be();
        if (be == null || !Container.stillValidBlockEntity(be, player)) {
            return null;
        }
        return be;
    }

    public static void handleCreateChannel(ServerPlayer player, long blockPos, String name) {
        DriveArrayBlockEntity be = bayFromMenu(player, blockPos);
        if (be == null) {
            return;
        }
        StorageFeedback result = createAndBind(player, be, name);
        StorageManager.get(player.level().getServer()).sendFeedback(player, result);
    }

    public static void handleBindChannel(ServerPlayer player, long blockPos, UUID channelId) {
        DriveArrayBlockEntity be = bayFromMenu(player, blockPos);
        if (be == null) {
            return;
        }
        StorageFeedback result = bind(player, be, channelId);
        StorageManager.get(player.level().getServer()).sendFeedback(player, result);
    }

    public static void handleUnbindChannel(ServerPlayer player, long blockPos) {
        DriveArrayBlockEntity be = bayFromMenu(player, blockPos);
        if (be == null) {
            return;
        }
        StorageFeedback result = unbind(player, be);
        StorageManager.get(player.level().getServer()).sendFeedback(player, result);
    }

    // ------------------------------------------------------------------ create / bind / unbind

    public static StorageFeedback createAndBind(ServerPlayer player, DriveArrayBlockEntity be, String rawName) {
        if (be == null || be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        if (be.boundChannel != null) {
            sendBayInfo(player, be);
            return StorageFeedback.ALREADY_BOUND;
        }
        String name = StorageRules.sanitizeChannelName(rawName);
        if (name == null) {
            return StorageFeedback.NAME_INVALID;
        }
        manager.onLogin(player);
        ChannelRecord channel = data.createChannel(UUID.randomUUID(), name, player.getUUID());
        StorageFeedback result = manager.mountChannel(be, channel);
        if (result != StorageFeedback.OK) {
            data.channels.remove(channel.id);
            data.markDirty();
        }
        sendBayInfo(player, be);
        return result;
    }

    public static StorageFeedback bind(ServerPlayer player, DriveArrayBlockEntity be, UUID channelId) {
        if (be == null || be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        if (be.boundChannel != null) {
            return StorageFeedback.ALREADY_BOUND;
        }
        ChannelRecord channel = data.findChannel(channelId);
        if (channel == null) {
            return StorageFeedback.CHANNEL_NOT_FOUND;
        }
        if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            return StorageFeedback.NOT_OWNER;
        }
        if (channel.boundArray != null) {
            return StorageFeedback.CHANNEL_IN_USE;
        }
        StorageFeedback result = manager.mountChannel(be, channel);
        sendBayInfo(player, be);
        return result;
    }

    public static StorageFeedback unbind(ServerPlayer player, DriveArrayBlockEntity be) {
        if (be == null) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        StorageManager manager = StorageManager.get(player.level().getServer());
        SuperbiaStorageData data = manager.data();
        if (be.boundChannel == null) {
            return StorageFeedback.NOT_BOUND;
        }
        ChannelRecord channel = data.findChannel(be.boundChannel);
        if (channel == null || !be.arrayId.equals(channel.boundArray)) {
            // Missing channel or a binding that belongs to another array: only clear the local side.
            be.boundChannel = null;
            manager.refreshDriveStacksFor(be);
            be.bumpInfoVersion();
            be.setChanged();
            data.markDirty();
            sendBayInfo(player, be);
            return channel == null ? StorageFeedback.CHANNEL_NOT_FOUND : StorageFeedback.NOT_BOUND;
        }
        if (!StorageRules.canManage(channel.owner, player.getUUID())) {
            return StorageFeedback.NOT_OWNER;
        }
        IntLongMap touched = new IntLongMap();
        channel.ledger.forEachType((typeId, count) -> touched.put(typeId, 1L));
        for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
            if (channel.ledger.driveAt(slot) != null) {
                channel.ledger.unmount(slot);
            }
        }
        channel.boundArray = null;
        channel.metaRevision++;
        be.boundChannel = null;
        manager.refreshDriveStacksFor(be);
        be.bumpInfoVersion();
        be.setChanged();
        data.markDirty();
        manager.sync().onMetaChanged(channel);
        manager.sync().onContentChanged(channel, touched);
        sendBayInfo(player, be);
        return StorageFeedback.OK;
    }

    // ------------------------------------------------------------------ bay slot write entry

    /**
     * Pure admission check for a slot write: returns {@link StorageFeedback#OK} exactly when
     * {@link #trySetBaySlot} would accept {@code newStack} in {@code slot} without changing anything.
     * Used by the menu slot so the vanilla click logic never removes an item from the cursor for a
     * write that would be rejected.
     */
    public static StorageFeedback diagnoseBaySlot(DriveArrayBlockEntity be, int slot, ItemStack newStack) {
        if (be == null || slot < 0 || slot >= DriveArrayBlockEntity.SLOT_COUNT) {
            return StorageFeedback.INVALID_REQUEST;
        }
        if (!(be.getLevel() instanceof ServerLevel serverLevel)) {
            return StorageFeedback.INTERNAL_ERROR;
        }
        StorageManager manager = StorageManager.get(serverLevel.getServer());
        SuperbiaStorageData data = manager.data();
        if (be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        if (!be.initialized) {
            manager.onArrayLoaded(be);
            if (!be.initialized || be.broken) {
                return StorageFeedback.ARRAY_BUSY;
            }
        }
        ItemStack incoming = newStack == null ? ItemStack.EMPTY : newStack;
        if (incoming.isEmpty()) {
            return StorageFeedback.OK;
        }
        if (!incoming.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
            return StorageFeedback.DRIVE_INVALID;
        }
        ItemStack old = be.drives.get(slot);
        UUID driveId = incoming.copyWithCount(1).get(ModDataComponents.DRIVE_ID.get());
        if (driveId != null) {
            UUID claimedBy = data.driveMounts.get(driveId);
            if (claimedBy != null) {
                if (claimedBy.equals(be.arrayId) && !old.isEmpty()
                        && driveId.equals(old.get(ModDataComponents.DRIVE_ID.get()))) {
                    return StorageFeedback.DRIVE_OCCUPIED;
                }
                return StorageFeedback.DRIVE_DUPLICATE;
            }
        }
        if (!old.isEmpty()) {
            return StorageFeedback.DRIVE_OCCUPIED;
        }
        ChannelRecord channel = boundChannelOf(data, be);
        if (channel == null) {
            return StorageFeedback.OK;
        }
        DriveLedger ledger = driveId == null ? new DriveLedger(UUID.randomUUID()) : data.findDrive(driveId);
        if (ledger == null) {
            ledger = new DriveLedger(driveId);
        }
        List<DriveLedger> ordered = new ArrayList<>();
        for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
            ordered.add(s == slot ? ledger : null);
        }
        return channel.ledger.diagnoseMountAll(ordered);
    }

    /**
     * The only write path into the ten physical drive slots. An empty {@code newStack} removes the
     * drive (unmounting it from the bound channel's ledger and releasing its claim).
     *
     * @return {@link StorageFeedback#OK} or the rejection reason; on rejection nothing changes
     */
    public static StorageFeedback trySetBaySlot(DriveArrayBlockEntity be, int slot, ItemStack newStack) {
        if (be == null || slot < 0 || slot >= DriveArrayBlockEntity.SLOT_COUNT) {
            return StorageFeedback.INVALID_REQUEST;
        }
        Level level = be.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return StorageFeedback.INTERNAL_ERROR;
        }
        StorageManager manager = StorageManager.get(serverLevel.getServer());
        SuperbiaStorageData data = manager.data();
        if (be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        if (!be.initialized) {
            // Reconcile world data and physical slots before the first modification of this array.
            manager.onArrayLoaded(be);
            if (!be.initialized || be.broken) {
                return StorageFeedback.ARRAY_BUSY;
            }
        }
        ItemStack old = be.drives.get(slot);
        ItemStack incoming = newStack == null ? ItemStack.EMPTY : newStack;
        ChannelRecord channel = boundChannelOf(data, be);

        if (incoming.isEmpty()) {
            if (old.isEmpty()) {
                return StorageFeedback.OK;
            }
            UUID oldId = old.get(ModDataComponents.DRIVE_ID.get());
            if (channel != null) {
                DriveLedger mounted = channel.ledger.driveAt(slot);
                if (oldId != null && mounted != null && mounted.id().equals(oldId)) {
                    // Refresh the stats of the outgoing stack while it is still stored in the array.
                    manager.refreshDriveStacksFor(be);
                    // Collect the affected types before the unmount: they all end up at their final
                    // counts (0 for types that only lived on this drive), so tombstones are streamed too.
                    IntLongMap touched = new IntLongMap();
                    channel.ledger.forEachType((typeId, count) -> touched.put(typeId, 1L));
                    channel.ledger.unmount(slot);
                    manager.sync().onContentChanged(channel, touched);
                    manager.sync().onMetaChanged(channel);
                }
            }
            if (oldId != null) {
                manager.releaseClaim(oldId, be.arrayId);
            }
            be.drives.set(slot, ItemStack.EMPTY);
            be.bumpInfoVersion();
            be.setChanged();
            data.markDirty();
            return StorageFeedback.OK;
        }

        if (!incoming.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())) {
            return StorageFeedback.DRIVE_INVALID;
        }
        ItemStack canonical = incoming.copyWithCount(1);
        UUID driveId = canonical.get(ModDataComponents.DRIVE_ID.get());
        if (driveId == null) {
            driveId = UUID.randomUUID();
            canonical.set(ModDataComponents.DRIVE_ID.get(), driveId);
        }
        UUID claimedBy = data.driveMounts.get(driveId);
        if (claimedBy != null) {
            if (claimedBy.equals(be.arrayId) && !old.isEmpty()
                    && driveId.equals(old.get(ModDataComponents.DRIVE_ID.get()))) {
                return StorageFeedback.DRIVE_OCCUPIED;
            }
            return StorageFeedback.DRIVE_DUPLICATE;
        }
        if (!old.isEmpty()) {
            return StorageFeedback.DRIVE_OCCUPIED;
        }
        boolean[] created = new boolean[1];
        DriveLedger ledger = data.getOrCreateDrive(driveId, created);
        data.driveMounts.put(driveId, be.arrayId);
        if (channel != null) {
            if (!channel.ledger.mount(slot, ledger)) {
                data.driveMounts.remove(driveId, be.arrayId);
                if (created[0]) {
                    data.drives.remove(driveId);
                }
                data.markDirty();
                if (channel.ledger.driveAt(slot) != null) {
                    return StorageFeedback.DRIVE_OCCUPIED;
                }
                if (channelHasDrive(channel.ledger, driveId)) {
                    return StorageFeedback.DRIVE_DUPLICATE;
                }
                return StorageFeedback.CAPACITY_OVERFLOW;
            }
        }
        canonical.set(ModDataComponents.DRIVE_STATS.get(), new DriveStats(ledger.typeCount(), ledger.totalCount()));
        be.drives.set(slot, canonical);
        be.setChanged();
        be.bumpInfoVersion();
        data.markDirty();
        if (channel != null) {
            manager.sync().onMetaChanged(channel);
            IntLongMap touched = new IntLongMap();
            ledger.forEach((typeId, count) -> touched.put(typeId, 1L));
            manager.afterContentMutation(channel, touched);
        }
        return StorageFeedback.OK;
    }
}
