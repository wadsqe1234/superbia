package com.superbia.storage;

import com.superbia.block.DriveArrayRegistrations;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.StorageFeedbackPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Target-26 storage runtime core: persisted data, player naming, sync ownership and the full
 * drive-array lifecycle. Networking lives in DriveArrayNetworking, InterfaceNetworking and
 * StorageNetworking, which are registered by the mod bootstrap.
 *
 * <p>Per-server storage runtime singleton (server main thread only). Owns the world data access, the
 * sync service and the runtime map of loaded drive arrays ({@code arrayId -> block entity}). All
 * content mutations funnel through {@link #afterContentMutation(ChannelRecord, IntLongMap)}.</p>
 *
 * <p>World data is authoritative for channel bindings and contents; the block entity is authoritative
 * for which drives are physically installed. {@link #onArrayLoaded(DriveArrayBlockEntity)} reconciles
 * the two on the first server tick of a loaded array and only touches state that actually differs.</p>
 *
 * <p>Target-26 adaptation: persistence uses {@code SuperbiaStorageData.TYPE}; the terminal
 * lifecycle hook {@link #onTerminalMenuClosed(ServerPlayer, StorageTerminalMenu)} now delegates to
 * the migrated {@link StorageTerminalService}. Everything else on the drive-array path is carried
 * over unchanged.</p>
 */
public final class StorageManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-storage");
    @Nullable private static StorageManager instance;
    private final MinecraftServer server;
    private final SuperbiaStorageData data;
    private final StorageSyncService sync;
    private final Map<UUID, DriveArrayBlockEntity> loadedArrays = new HashMap<>();

    private StorageManager(MinecraftServer server) {
        this.server = server;
        this.data = server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(SuperbiaStorageData.TYPE);
        this.sync = new StorageSyncService(this);
    }

    public static StorageManager get(MinecraftServer server) {
        StorageManager current = instance;
        if (current == null || current.server != server) {
            current = new StorageManager(server);
            instance = current;
            LOGGER.info("[superbia/storage] core ready ({} drive ledger(s), {} channel(s))",
                    current.data.drives.size(), current.data.channels.size());
        }
        return current;
    }

    @Nullable public static StorageManager getIfPresent(MinecraftServer server) {
        StorageManager current = instance;
        return current != null && current.server == server ? current : null;
    }

    public static void onServerStopped(MinecraftServer server) {
        StorageManager current = instance;
        if (current != null && current.server == server) {
            current.sync.resetAll();
            current.loadedArrays.clear();
            instance = null;
        }
    }

    // ------------------------------------------------------------------ accessors

    public MinecraftServer server() { return this.server; }
    public SuperbiaStorageData data() { return this.data; }
    public StorageSyncService sync() { return this.sync; }

    public Map<UUID, DriveArrayBlockEntity> loadedArrays() {
        return this.loadedArrays;
    }

    /** Display name for a UUID: cached name, then online player name, then a short UUID prefix. */
    public String resolveName(@Nullable UUID id) {
        if (id == null) return "";
        String cached = this.data.knownNames.get(id);
        if (cached != null && !cached.isEmpty()) return cached;
        ServerPlayer online = this.server.getPlayerList().getPlayer(id);
        if (online != null) {
            String name = online.getScoreboardName();
            this.data.knownNames.put(id, name);
            this.data.markDirty();
            return name;
        }
        return id.toString().substring(0, 8);
    }

    // ------------------------------------------------------------------ networking helpers

    public void sendTo(ServerPlayer player, CustomPacketPayload payload) {
        if (player != null && !player.hasDisconnected()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public void sendFeedback(ServerPlayer player, StorageFeedback feedback) {
        this.sendTo(player, new StorageFeedbackPayload(feedback.ordinal()));
    }

    // ------------------------------------------------------------------ tick / player lifecycle

    public void tick() {
        // Chunk unload only marks block entities removed; forget them so the map never holds stale arrays.
        this.loadedArrays.values().removeIf(be -> be.isRemoved() || be.broken);
        this.sync.tick();
    }

    public void onLogin(ServerPlayer player) {
        String name = player.getScoreboardName();
        String previous = this.data.knownNames.put(player.getUUID(), name);
        if (!name.equals(previous)) this.data.markDirty();
    }

    public void onLogout(ServerPlayer player) { this.sync.unsubscribe(player); }

    /** Drops the closing player's sync subscription and runs the terminal service cleanup. */
    public void onTerminalMenuClosed(ServerPlayer player, StorageTerminalMenu menu) {
        this.sync.unsubscribe(player);
        StorageTerminalService.onMenuClosed(player);
    }

    // ------------------------------------------------------------------ array lifecycle

    private static boolean isDriveItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
    }

    private static boolean isDriveStackFor(ItemStack stack, UUID driveId) {
        return isDriveItem(stack) && driveId.equals(stack.get(ModDataComponents.DRIVE_ID.get()));
    }

    /**
     * Pops the stack of a physical slot into the world and clears the slot. Returns {@code true} when the
     * slot was cleared; without a server level the slot is left untouched so nothing can be lost.
     */
    private static boolean popAndClear(DriveArrayBlockEntity be, int slot) {
        ItemStack stack = be.drives.get(slot);
        if (stack.isEmpty()) {
            return false;
        }
        if (!(be.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        Block.popResource(level, be.getBlockPos(), stack.copy());
        be.drives.set(slot, ItemStack.EMPTY);
        return true;
    }

    /**
     * Called on the first server tick of a loaded array (including arrays created by {@code /setblock}).
     * Reconciles the world data with the physical drive slots:
     * <ul>
     *   <li>duplicate array ids of two live arrays give the newcomer a fresh id and drop its binding;</li>
     *   <li>a bound channel and this array must agree; otherwise the local binding is cleared;</li>
     *   <li>drives the channel expects but that are missing are unmounted and their claim released;</li>
     *   <li>valid unique drives without a mount are claimed (and mounted when bound); invalid or
     *       duplicated handles are popped into the world;</li>
     *   <li>claims of this array that no longer match a physical drive are removed.</li>
     * </ul>
     * A consistent array is registered without marking anything dirty or notifying subscribers.
     */
    public void onArrayLoaded(DriveArrayBlockEntity be) {
        if (be.broken) {
            be.initialized = true;
            return;
        }
        if (!(be.getLevel() instanceof ServerLevel)) {
            // Drops need the server level; leave everything untouched and retry on a later tick.
            return;
        }
        boolean repaired = false;
        if (be.arrayId == null) {
            be.arrayId = UUID.randomUUID();
            repaired = true;
        }
        DriveArrayBlockEntity other = this.loadedArrays.get(be.arrayId);
        if (other != null && other != be) {
            if (other.isRemoved() || other.broken || other.getLevel() == null) {
                // The previous holder was unloaded or replaced: this is the same array coming back.
                this.loadedArrays.remove(be.arrayId, other);
            } else {
                // A second live array with the same id (copied block entity data): fresh identity, no binding.
                be.arrayId = UUID.randomUUID();
                be.boundChannel = null;
                repaired = true;
            }
        }

        ChannelRecord channel = null;
        if (be.boundChannel != null) {
            channel = this.data.findChannel(be.boundChannel);
            if (channel == null || !be.arrayId.equals(channel.boundArray)) {
                be.boundChannel = null;
                channel = null;
                repaired = true;
            }
        }

        boolean channelChanged = false;
        Set<UUID> presentIds = new HashSet<>();
        IntLongMap touched = new IntLongMap();

        if (channel != null) {
            channel.ledger.forEachType((typeId, count) -> touched.put(typeId, 1L));

            // Pass 1: every drive the channel ledger expects must be physically present with the same id.
            for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
                DriveLedger expected = channel.ledger.driveAt(slot);
                if (expected == null) {
                    continue;
                }
                UUID expectedId = expected.id();
                ItemStack physical = be.drives.get(slot);
                if (isDriveStackFor(physical, expectedId)) {
                    presentIds.add(expectedId);
                    if (physical.getCount() != 1) {
                        be.drives.set(slot, physical.copyWithCount(1));
                        repaired = true;
                    }
                    if (this.data.findDrive(expectedId) == null) {
                        this.data.getOrCreateDrive(expectedId, null);
                        repaired = true;
                    }
                    UUID previous = this.data.driveMounts.put(expectedId, be.arrayId);
                    if (previous == null || !previous.equals(be.arrayId)) {
                        repaired = true;
                    }
                } else {
                    // Expected drive is physically missing: remove it from the channel aggregate and
                    // release this array's claim. Its ledger record stays in the world data.
                    channel.ledger.unmount(slot);
                    this.data.driveMounts.remove(expectedId, be.arrayId);
                    channelChanged = true;
                    repaired = true;
                }
            }

            // Pass 2: physical stacks in slots the ledger does not cover (new or replaced drives).
            for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
                if (channel.ledger.driveAt(slot) != null) {
                    continue;
                }
                ItemStack physical = be.drives.get(slot);
                if (physical.isEmpty()) {
                    continue;
                }
                if (!isDriveItem(physical)) {
                    if (popAndClear(be, slot)) {
                        repaired = true;
                    }
                    continue;
                }
                ItemStack canonical = physical.copyWithCount(1);
                boolean stackChanged = physical.getCount() != 1;
                UUID driveId = canonical.get(ModDataComponents.DRIVE_ID.get());
                if (driveId == null) {
                    driveId = UUID.randomUUID();
                    canonical.set(ModDataComponents.DRIVE_ID.get(), driveId);
                    stackChanged = true;
                }
                UUID claim = this.data.driveMounts.get(driveId);
                if (presentIds.contains(driveId) || (claim != null && !claim.equals(be.arrayId))) {
                    // Duplicate handle: already mounted in this channel or claimed by another array.
                    if (popAndClear(be, slot)) {
                        repaired = true;
                    }
                    continue;
                }
                boolean[] created = new boolean[1];
                DriveLedger ledger = this.data.getOrCreateDrive(driveId, created);
                if (created[0]) {
                    repaired = true;
                }
                if (claim == null) {
                    this.data.driveMounts.put(driveId, be.arrayId);
                    repaired = true;
                }
                if (!channel.ledger.mount(slot, ledger)) {
                    // Cannot be mounted here (capacity overflow or conflicting slot): hand it back as an item.
                    this.data.driveMounts.remove(driveId, be.arrayId);
                    if (created[0]) {
                        this.data.drives.remove(driveId);
                    }
                    if (popAndClear(be, slot)) {
                        repaired = true;
                    }
                    continue;
                }
                be.drives.set(slot, canonical);
                presentIds.add(driveId);
                channelChanged = true;
                repaired = true;
            }
        } else {
            // Unbound array: keep every valid, unique drive claimed by this array; drop everything else.
            for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
                ItemStack physical = be.drives.get(slot);
                if (physical.isEmpty()) {
                    continue;
                }
                if (!isDriveItem(physical)) {
                    if (popAndClear(be, slot)) {
                        repaired = true;
                    }
                    continue;
                }
                ItemStack canonical = physical.copyWithCount(1);
                boolean stackChanged = physical.getCount() != 1;
                UUID driveId = canonical.get(ModDataComponents.DRIVE_ID.get());
                if (driveId == null) {
                    driveId = UUID.randomUUID();
                    canonical.set(ModDataComponents.DRIVE_ID.get(), driveId);
                    stackChanged = true;
                }
                UUID claim = this.data.driveMounts.get(driveId);
                if (presentIds.contains(driveId) || (claim != null && !claim.equals(be.arrayId))) {
                    if (popAndClear(be, slot)) {
                        repaired = true;
                    }
                    continue;
                }
                boolean[] created = new boolean[1];
                this.data.getOrCreateDrive(driveId, created);
                if (created[0]) {
                    repaired = true;
                }
                if (claim == null) {
                    this.data.driveMounts.put(driveId, be.arrayId);
                    repaired = true;
                }
                if (stackChanged) {
                    be.drives.set(slot, canonical);
                    repaired = true;
                }
                presentIds.add(driveId);
            }
        }

        // Remove claims that still point at this array but no longer have a matching physical drive.
        Iterator<Map.Entry<UUID, UUID>> it = this.data.driveMounts.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, UUID> entry = it.next();
            if (entry.getValue().equals(be.arrayId) && !presentIds.contains(entry.getKey())) {
                it.remove();
                repaired = true;
            }
        }

        // Display-only stats are always recomputed; this marks the block entity dirty only when they differ.
        refreshDriveStacksFor(be);

        if (repaired || channelChanged) {
            this.data.markDirty();
            be.setChanged();
            be.bumpInfoVersion();
        }
        this.loadedArrays.put(be.arrayId, be);
        be.initialized = true;

        if (channel != null && channelChanged) {
            // Mounts/unmounts changed both the capacity (meta) and the per-type totals (content).
            // Include types introduced by drives mounted during reconciliation (not only those that
            // existed before it); removed types are already in the map from the pre-reconcile pass
            // and onContentChanged resolves them to their final count (0) from the ledger.
            channel.ledger.forEachType((typeId, count) -> touched.put(typeId, 1L));
            this.sync.onMetaChanged(channel);
            this.sync.onContentChanged(channel, touched);
        }
    }

    /**
     * Called from the block's {@code setPlacedBy} on the server after the block entity received its
     * implicit components. Claims installed drives and re-binds the carried channel when allowed.
     */
    public void onArrayPlaced(ServerPlayer player, DriveArrayBlockEntity be, ItemStack placedStack) {
        if (be.arrayId == null) {
            be.arrayId = UUID.randomUUID();
        }
        be.initialized = true;
        be.broken = false;
        this.loadedArrays.put(be.arrayId, be);

        claimDrives(be);
        UUID carried = be.placedChannel;
        be.placedChannel = null;
        if (carried != null) {
            ChannelRecord channel = this.data.findChannel(carried);
            if (channel != null && channel.boundArray == null && channel.owner.equals(player.getUUID())) {
                StorageFeedback result = mountChannel(be, channel);
                if (result != StorageFeedback.OK) {
                    LOGGER.warn("[superbia/storage] could not restore channel binding for array {}: {}",
                            be.arrayId, result);
                }
            }
        }
        refreshDriveStacksFor(be);
        be.bumpInfoVersion();
        be.setChanged();
        this.data.markDirty();
        sendTo(player, StorageBayService.buildBayInfo(player, be));
    }

    /** Claims each installed drive for this array (drops conflicting copies back into the world). */
    private void claimDrives(DriveArrayBlockEntity be) {
        for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.drives.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (!isDriveItem(stack)) {
                popAndClear(be, slot);
                continue;
            }
            ItemStack canonical = stack.copyWithCount(1);
            UUID driveId = canonical.get(ModDataComponents.DRIVE_ID.get());
            if (driveId == null) {
                driveId = UUID.randomUUID();
                canonical.set(ModDataComponents.DRIVE_ID.get(), driveId);
            }
            if (this.data.driveMounts.containsKey(driveId)) {
                // Already owned by this array's other slot or by another array: a duplicated handle.
                popAndClear(be, slot);
                continue;
            }
            this.data.getOrCreateDrive(driveId, null);
            this.data.driveMounts.put(driveId, be.arrayId);
            be.drives.set(slot, canonical);
        }
    }

    /**
     * Mounts every drive currently installed in the array into the channel ledger and records the
     * binding on both sides. All-or-nothing: on failure nothing is bound or mounted.
     */
    public StorageFeedback mountChannel(DriveArrayBlockEntity be, ChannelRecord channel) {
        if (be.broken) {
            return StorageFeedback.ARRAY_BUSY;
        }
        if (be.boundChannel != null || channel.boundArray != null) {
            return StorageFeedback.ALREADY_BOUND;
        }
        ChannelLedger ledger = channel.ledger;
        List<DriveLedger> ordered = new ArrayList<>();
        for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
            ordered.add(null);
        }
        for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
            ItemStack stack = be.drives.get(s);
            if (stack.isEmpty()) {
                continue;
            }
            UUID driveId = stack.get(ModDataComponents.DRIVE_ID.get());
            if (driveId == null || !be.arrayId.equals(this.data.driveMounts.get(driveId))) {
                return StorageFeedback.DRIVE_INVALID;
            }
            ordered.set(s, this.data.getOrCreateDrive(driveId, null));
        }
        StorageFeedback check = ledger.diagnoseMountAll(ordered);
        if (check != StorageFeedback.OK) {
            return check;
        }
        if (!ledger.mountAll(ordered)) {
            return StorageFeedback.INTERNAL_ERROR;
        }
        channel.boundArray = be.arrayId;
        be.boundChannel = channel.id;
        channel.metaRevision++;
        refreshDriveStacksFor(be);
        be.bumpInfoVersion();
        be.setChanged();
        this.data.markDirty();
        this.sync.onMetaChanged(channel);
        this.sync.onContentChanged(channel, ledgerSnapshotKeys(ledger));
        return StorageFeedback.OK;
    }

    private static IntLongMap ledgerSnapshotKeys(ChannelLedger ledger) {
        IntLongMap keys = new IntLongMap();
        ledger.forEachType((typeId, count) -> keys.put(typeId, 1L));
        return keys;
    }

    /**
     * Handles array destruction: idempotent, releases the channel (which stays as an empty channel),
     * releases the drive claims, clears the block entity and returns the single array item stack
     * carrying the installed drives and (while bound) the channel binding.
     */
    public ItemStack onArrayBroken(DriveArrayBlockEntity be) {
        if (be.broken) {
            return ItemStack.EMPTY;
        }
        be.broken = true;
        UUID arrayId = be.arrayId;
        if (arrayId != null) {
            this.loadedArrays.remove(arrayId, be);
        }

        ChannelRecord channel = be.boundChannel == null ? null : this.data.findChannel(be.boundChannel);
        if (channel != null && (arrayId == null || !arrayId.equals(channel.boundArray))) {
            // Stale binding: the channel belongs to another array, so leave it untouched.
            channel = null;
        }
        if (channel == null) {
            be.boundChannel = null;
        }

        // Bring the display-only stats up to date while the stacks are still in the array.
        refreshDriveStacksFor(be);

        // The dropped item carries the installed drives and, while validly bound, the channel binding.
        ItemStack drop = new ItemStack(DriveArrayRegistrations.ITEM.get());
        drop.applyComponents(be.collectComponents());
        if (channel != null) {
            drop.set(ModDataComponents.ARRAY_CHANNEL_NAME.get(), channel.name);
        }

        if (channel != null) {
            IntLongMap removedTypes = new IntLongMap();
            channel.ledger.forEachType((typeId, count) -> removedTypes.put(typeId, 1L));
            for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
                if (channel.ledger.driveAt(s) != null) {
                    channel.ledger.unmount(s);
                }
            }
            channel.boundArray = null;
            channel.metaRevision++;
            be.boundChannel = null;
            this.sync.onMetaChanged(channel);
            // Every removed type now has final count 0 in the ledger, so subscribers receive tombstones.
            this.sync.onContentChanged(channel, removedTypes);
        }

        for (int s = 0; s < DriveArrayBlockEntity.SLOT_COUNT; s++) {
            be.drives.set(s, ItemStack.EMPTY);
        }
        if (arrayId != null) {
            // Release every claim of this array, including stale ones without a physical slot.
            this.data.driveMounts.values().removeIf(arrayId::equals);
        }
        be.bumpInfoVersion();
        be.setChanged();
        this.data.markDirty();
        return drop;
    }

    public void releaseClaim(UUID driveId, UUID arrayId) {
        if (driveId != null && arrayId != null) {
            this.data.driveMounts.remove(driveId, arrayId);
            this.data.markDirty();
        }
    }

    // ------------------------------------------------------------------ stats cache

    /** Recomputes the display-only {@code drive_stats} components on the drives installed in the bound array. */
    public void refreshDriveStacks(ChannelRecord channel) {
        if (channel == null || channel.boundArray == null) {
            return;
        }
        DriveArrayBlockEntity be = this.loadedArrays.get(channel.boundArray);
        if (be == null || be.broken) {
            return;
        }
        refreshDriveStacksFor(be);
    }

    /** Recomputes {@code drive_stats} on every drive stack of a concrete block entity from the world ledgers. */
    public void refreshDriveStacksFor(DriveArrayBlockEntity be) {
        boolean changed = false;
        for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = be.drives.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            UUID driveId = stack.get(ModDataComponents.DRIVE_ID.get());
            if (driveId == null) {
                continue;
            }
            DriveLedger ledger = this.data.findDrive(driveId);
            DriveStats stats = ledger == null ? DriveStats.EMPTY : new DriveStats(ledger.typeCount(), ledger.totalCount());
            if (!stats.equals(stack.get(ModDataComponents.DRIVE_STATS.get()))) {
                stack.set(ModDataComponents.DRIVE_STATS.get(), stats);
                changed = true;
            }
        }
        if (changed) {
            be.setChanged();
        }
    }

    // ------------------------------------------------------------------ content / meta hooks

    /** Single exit for content mutations: persists world data, refreshes stats, streams deltas and bumps info. */
    public void afterContentMutation(ChannelRecord channel, IntLongMap changedFinalCounts) {
        this.data.markDirty();
        refreshDriveStacks(channel);
        this.sync.onContentChanged(channel, changedFinalCounts);
        if (channel.boundArray != null) {
            DriveArrayBlockEntity be = this.loadedArrays.get(channel.boundArray);
            if (be != null) {
                be.bumpInfoVersion();
            }
        }
    }

    public void onChannelMetaChanged(ChannelRecord channel) {
        this.data.markDirty();
        this.sync.onMetaChanged(channel);
        bumpBoundArrayInfo(channel);
    }

    public void onChannelDeleted(@Nullable ChannelRecord channel) {
        if (channel == null) return;
        this.sync.onClosed(channel.id, ClosedReason.DELETED);
        if (channel.boundArray != null) {
            DriveArrayBlockEntity be = this.loadedArrays.get(channel.boundArray);
            if (be != null) {
                be.boundChannel = null;
                be.bumpInfoVersion();
                be.setChanged();
            }
            channel.boundArray = null;
        }
        this.data.markDirty();
    }

    public void onAccessRulesChanged(ChannelRecord channel) {
        this.data.markDirty();
        this.sync.onAccessRulesChanged(channel);
        bumpBoundArrayInfo(channel);
    }

    /** Lets an open bay menu re-send its info when channel metadata shown there (name, access) changed. */
    private void bumpBoundArrayInfo(ChannelRecord channel) {
        if (channel.boundArray == null) {
            return;
        }
        DriveArrayBlockEntity be = this.loadedArrays.get(channel.boundArray);
        if (be != null && !be.broken) {
            be.bumpInfoVersion();
        }
    }
}
