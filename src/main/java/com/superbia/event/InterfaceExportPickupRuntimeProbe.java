package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import io.netty.channel.embedded.EmbeddedChannel;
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
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the black-hole interface EXTRACT pass and
 * auto-pickup capacity branches, driven directly through {@code StorageInterfaceService.tick} on a
 * real placed interface block entity and a real channel ledger:
 * <ul>
 *   <li>three 50-item types drain across three ticks under the 64-item transfer budget: the first
 *       tick takes all of type 0 and 14 of type 1, the next tick starts at type 2 (cursor
 *       rotation), tops up the partial stack and takes 14 more, the third finishes type 1;</li>
 *   <li>inserting a brand new type bumps ledger typeGeneration and rebuilds the export cache;</li>
 *   <li>an EXTRACT whitelist with no filters/tags blocks extraction entirely before any cache work;</li>
 *   <li>adding a whitelist filter bumps infoVersion, rebuilds the cache and extracts only the
 *       whitelisted type;</li>
 *   <li>a blacklist excludes a present type while a newly inserted type joins the rebuilt cache;</li>
 *   <li>auto-pickup takes at most PICKUP_ITEMS_PER_STEP from a 100-item drop, leaves the remainder
 *       on the ground and the same tick's insert pass empties the buffer; the next tick picks up
 *       and inserts the rest and discards the drop;</li>
 *   <li>bucketRoom caps pickup to the single free unit on a partial 63/64 stack while the same tick
 *       only moves the first full buffer slot into the ledger.</li>
 * </ul>
 * No fake player, menu, payload or client code is involved. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class InterfaceExportPickupRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/interface-export-probe");
    private InterfaceExportPickupRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID ownerId = UUID.nameUUIDFromBytes("superbia-interface-export-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        BlockPos pos = new BlockPos(500, 140, 500);
        ChunkPos chunkPos = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        BlockState originalState = level.getBlockState(pos);
        int passed = 0;
        BlackholeInterfaceBlockEntity be = null;
        boolean nudged = false;
        try {
            LOG.info("[interface-export-probe] interface export/pickup smoke begin at {}", pos);
            ChannelRecord channel = data.createChannel(channelId, "export-chan", ownerId);
            channel.mode = AccessMode.PRIVATE;
            DriveLedger drive = data.getOrCreateDrive(driveId, null);
            int cobbleId = data.types.intern(new ItemStack(Items.COBBLESTONE));
            int dirtId = data.types.intern(new ItemStack(Items.DIRT));
            int stoneId = data.types.intern(new ItemStack(Items.STONE));
            int[] rawIds = {cobbleId, dirtId, stoneId};
            Item[] rawItems = {Items.COBBLESTONE, Items.DIRT, Items.STONE};
            Integer[] order = {0, 1, 2};
            Arrays.sort(order, Comparator.comparingInt(index -> rawIds[index]));
            int id0 = rawIds[order[0]];
            int id1 = rawIds[order[1]];
            int id2 = rawIds[order[2]];
            Item item0 = rawItems[order[0]];
            Item item1 = rawItems[order[1]];
            Item item2 = rawItems[order[2]];
            for (int typeId : rawIds) {
                drive.add(typeId, 50L);
            }
            if (!channel.ledger.mount(0, drive)) {
                throw new AssertionError("interface export probe channel mount failed");
            }
            data.knownNames.put(ownerId, "ExportOwner");

            level.setBlock(pos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity blockEntity)) {
                throw new AssertionError("interface block entity not created");
            }
            be = blockEntity;
            be.owner = ownerId;
            be.boundChannel = channelId;
            be.boundBy = ownerId;
            be.lastBindingActive = false;
            be.mode = BlackholeInterfaceBlockEntity.MODE_EXTRACT;
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_BLACKLIST;
            be.filters.clear();
            be.tagFilters.clear();
            be.autoPickup = false;
            be.exportTypeCache.clear();
            be.exportCursor = 0;
            be.exportCacheChannelId = null;
            be.exportCacheGeneration = -1L;
            be.exportCacheInfoVersion = -1L;
            be.setChanged();
            nudgeChunkVisibility(level, chunkPos, FullChunkStatus.ENTITY_TICKING);
            nudged = true;
            passed = check(be.getBlockPos().equals(pos) && !be.isRemoved()
                            && channel.ledger.typeCount() == 3 && channel.ledger.totalCount() == 150L
                            && channel.ledger.revision() == 1L
                            && id0 != id1 && id1 != id2 && id0 != id2 && channel.ledger.getCount(id0) == 50L
                            && channel.ledger.getCount(id1) == 50L && channel.ledger.getCount(id2) == 50L
                            && bufferTotal(be) == 0 && be.exportTypeCache.isEmpty()
                            && be.exportCacheChannelId == null && be.exportCacheGeneration == -1L
                            && be.exportCacheInfoVersion == -1L,
                    passed, "interface block entity is placed with a private owned binding and a three-type 150-item ledger at revision 1, buffer empty and export cache cold");

            // ---------- three ticks under the 64-item transfer budget with cursor rotation ----------
            long revBeforeTick1 = channel.ledger.revision();
            StorageInterfaceService.tick(be, manager);
            passed = check(be.lastBindingActive && "export-chan".equals(be.boundChannelName)
                            && channel.ledger.revision() == revBeforeTick1 + 2L
                            && channel.ledger.getCount(id0) == 0L && channel.ledger.getCount(id1) == 36L
                            && channel.ledger.getCount(id2) == 50L && channel.ledger.totalCount() == 86L
                            && be.items.get(0).is(item0) && be.items.get(0).getCount() == 50
                            && be.items.get(1).is(item1) && be.items.get(1).getCount() == 14
                            && bufferTotal(be) == 64 && slotsAboveEmpty(be, 1)
                            && be.exportTypeCache.equals(List.of(id0, id1, id2)) && be.exportCursor == 2
                            && channelId.equals(be.exportCacheChannelId)
                            && be.exportCacheGeneration == channel.ledger.typeGeneration()
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "first extract tick takes all 50 of type 0 and 14 of type 1, fills the buffer with 50+14 and leaves the cache at cursor 2");

            long revBeforeTick2 = channel.ledger.revision();
            StorageInterfaceService.tick(be, manager);
            passed = check(channel.ledger.revision() == revBeforeTick2 + 2L
                            && channel.ledger.getCount(id0) == 0L && channel.ledger.getCount(id1) == 22L
                            && channel.ledger.getCount(id2) == 0L && channel.ledger.totalCount() == 22L
                            && be.items.get(0).is(item0) && be.items.get(0).getCount() == 50
                            && be.items.get(1).is(item1) && be.items.get(1).getCount() == 28
                            && be.items.get(2).is(item2) && be.items.get(2).getCount() == 50
                            && bufferTotal(be) == 128 && slotsAboveEmpty(be, 2)
                            && be.exportTypeCache.equals(List.of(id1, id2)) && be.exportCursor == 1
                            && be.exportCacheGeneration == channel.ledger.typeGeneration()
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "second extract tick rotates to type 2, drains it into a new slot, tops the partial type-1 stack up to 28 with 14 more and lazily drops type 0 from the cache");

            long revBeforeTick3 = channel.ledger.revision();
            StorageInterfaceService.tick(be, manager);
            passed = check(channel.ledger.revision() == revBeforeTick3 + 1L
                            && channel.ledger.getCount(id0) == 0L && channel.ledger.getCount(id1) == 0L
                            && channel.ledger.getCount(id2) == 0L && channel.ledger.totalCount() == 0L
                            && channel.ledger.typeCount() == 0 && channel.ledger.revision() == 6L
                            && be.items.get(0).is(item0) && be.items.get(0).getCount() == 50
                            && be.items.get(1).is(item1) && be.items.get(1).getCount() == 50
                            && be.items.get(2).is(item2) && be.items.get(2).getCount() == 50
                            && bufferTotal(be) == 150 && slotsAboveEmpty(be, 2)
                            && be.exportTypeCache.equals(List.of(id1)) && be.exportCursor == 0
                            && be.exportCacheGeneration == channel.ledger.typeGeneration()
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "third extract tick tops the type-1 partial stack up to 50 and empties the ledger, buffer 50+50+50 and cache holding only the lazily kept id at cursor 0");

            // ---------- a brand new ledger type bumps typeGeneration and rebuilds the cache ----------
            clearBuffer(be);
            long revBeforeGold = channel.ledger.revision();
            long generationBeforeGold = channel.ledger.typeGeneration();
            int goldType = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            long goldAdded = channel.ledger.insert(goldType, 30L, false);
            IntLongMap goldChanged = new IntLongMap();
            goldChanged.put(goldType, 1L);
            manager.afterContentMutation(channel, goldChanged);
            long generationAfterGold = channel.ledger.typeGeneration();
            StorageInterfaceService.tick(be, manager);
            passed = check(goldAdded == 30L && generationAfterGold != generationBeforeGold
                            && channel.ledger.typeGeneration() == generationAfterGold
                            && channel.ledger.revision() == revBeforeGold + 2L
                            && channel.ledger.getCount(goldType) == 0L && channel.ledger.totalCount() == 0L
                            && channel.ledger.typeCount() == 0
                            && be.items.get(0).is(Items.GOLD_INGOT) && be.items.get(0).getCount() == 30
                            && bufferTotal(be) == 30 && slotsAboveEmpty(be, 0)
                            && be.exportTypeCache.equals(List.of(goldType)) && be.exportCursor == 0
                            && be.exportCacheChannelId.equals(channelId)
                            && be.exportCacheGeneration == generationAfterGold
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "inserting a new gold type bumps typeGeneration; the next tick rebuilds the cache to just gold and extracts all 30 into slot 0");

            // ---------- whitelist without any filter or tag blocks extraction before cache work ----------
            clearBuffer(be);
            long cobbleAdded = channel.ledger.insert(cobbleId, 20L, false);
            long dirtAdded = channel.ledger.insert(dirtId, 20L, false);
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_WHITELIST;
            be.filters.clear();
            be.tagFilters.clear();
            be.bumpInfoVersion();
            long revBeforeWhitelistEmpty = channel.ledger.revision();
            long infoVersionBefore = be.infoVersion();
            long cacheGenerationBefore = be.exportCacheGeneration;
            long cacheInfoVersionBefore = be.exportCacheInfoVersion;
            int cursorBefore = be.exportCursor;
            List<Integer> cacheBefore = new ArrayList<>(be.exportTypeCache);
            StorageInterfaceService.tick(be, manager);
            passed = check(cobbleAdded == 20L && dirtAdded == 20L
                            && channel.ledger.getCount(cobbleId) == 20L && channel.ledger.getCount(dirtId) == 20L
                            && channel.ledger.totalCount() == 40L
                            && channel.ledger.revision() == revBeforeWhitelistEmpty
                            && bufferTotal(be) == 0 && be.infoVersion() == infoVersionBefore
                            && be.exportTypeCache.equals(cacheBefore) && be.exportCursor == cursorBefore
                            && be.exportCacheGeneration == cacheGenerationBefore
                            && be.exportCacheInfoVersion == cacheInfoVersionBefore,
                    passed, "an EXTRACT whitelist with no filters or tag filters returns before cache work and transfers nothing from the 40 ledger items");

            // ---------- adding a whitelist filter bumps infoVersion, rebuilds and extracts only it ----------
            be.filters.add(new ItemStack(Items.DIRT));
            be.bumpInfoVersion();
            long revBeforeWhitelistFilter = channel.ledger.revision();
            StorageInterfaceService.tick(be, manager);
            passed = check(channel.ledger.revision() == revBeforeWhitelistFilter + 1L
                            && channel.ledger.getCount(dirtId) == 0L && channel.ledger.getCount(cobbleId) == 20L
                            && channel.ledger.totalCount() == 20L
                            && be.items.get(0).is(Items.DIRT) && be.items.get(0).getCount() == 20
                            && bufferTotal(be) == 20 && slotsAboveEmpty(be, 0)
                            && be.exportTypeCache.equals(List.of(dirtId)) && be.exportCursor == 0
                            && be.exportCacheGeneration == channel.ledger.typeGeneration()
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "adding a dirt whitelist filter bumps infoVersion; the rebuilt cache contains only dirt and the tick extracts its 20 items while leaving cobblestone in the ledger");

            // ---------- blacklist excludes a present type while a fresh type joins the rebuilt cache ----------
            clearBuffer(be);
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_BLACKLIST;
            be.filters.clear();
            be.filters.add(new ItemStack(Items.DIRT));
            be.bumpInfoVersion();
            long dirtReAdded = channel.ledger.insert(dirtId, 15L, false);
            int emeraldType = data.types.intern(new ItemStack(Items.EMERALD));
            long emeraldAdded = channel.ledger.insert(emeraldType, 10L, false);
            long revBeforeBlacklistTick = channel.ledger.revision();
            int firstExpected = Math.min(cobbleId, emeraldType);
            int secondExpected = Math.max(cobbleId, emeraldType);
            Item firstItem = firstExpected == cobbleId ? Items.COBBLESTONE : Items.EMERALD;
            int firstCount = firstExpected == cobbleId ? 20 : 10;
            Item secondItem = secondExpected == cobbleId ? Items.COBBLESTONE : Items.EMERALD;
            int secondCount = secondExpected == cobbleId ? 20 : 10;
            StorageInterfaceService.tick(be, manager);
            passed = check(dirtReAdded == 15L && emeraldAdded == 10L
                            && channel.ledger.revision() == revBeforeBlacklistTick + 2L
                            && channel.ledger.getCount(dirtId) == 15L && channel.ledger.totalCount() == 15L
                            && channel.ledger.getCount(cobbleId) == 0L && channel.ledger.getCount(emeraldType) == 0L
                            && be.items.get(0).is(firstItem) && be.items.get(0).getCount() == firstCount
                            && be.items.get(1).is(secondItem) && be.items.get(1).getCount() == secondCount
                            && bufferTotal(be) == 30 && slotsAboveEmpty(be, 1)
                            && be.exportTypeCache.equals(List.of(firstExpected, secondExpected))
                            && be.exportCursor == 0
                            && be.exportCacheGeneration == channel.ledger.typeGeneration()
                            && be.exportCacheInfoVersion == be.infoVersion(),
                    passed, "under a dirt blacklist the rebuilt cache holds only cobblestone and the newly inserted emerald in id order; both are extracted and the 15 dirt items stay in the ledger");

            // ---------- auto-pickup of a 100-item drop across two ticks ----------
            clearBuffer(be);
            be.mode = BlackholeInterfaceBlockEntity.MODE_INSERT;
            be.autoPickup = true;
            be.pickupRadius = 2;
            be.filters.clear();
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_BLACKLIST;
            be.bumpInfoVersion();
            long revBeforePickup = channel.ledger.revision();
            ItemEntity bigDrop = new ItemEntity(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    new ItemStack(Items.COBBLESTONE, 100));
            if (!level.addFreshEntity(bigDrop)) {
                throw new AssertionError("big pickup drop was not added");
            }
            StorageInterfaceService.tick(be, manager);
            passed = check(be.lastBindingActive && be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT
                            && bigDrop.isAlive() && !bigDrop.isRemoved()
                            && bigDrop.getItem().is(Items.COBBLESTONE) && bigDrop.getItem().getCount() == 36
                            && bufferTotal(be) == 0
                            && channel.ledger.revision() == revBeforePickup + 1L
                            && channel.ledger.getCount(cobbleId) == 64L && channel.ledger.getCount(dirtId) == 15L
                            && channel.ledger.totalCount() == 79L,
                    passed, "auto-pickup takes only PICKUP_ITEMS_PER_STEP=64 from a 100-item drop, the same tick's insert pass moves all 64 into the ledger leaving the buffer empty and 36 items on the ground");

            StorageInterfaceService.tick(be, manager);
            passed = check(bigDrop.isRemoved() && bufferTotal(be) == 0
                            && channel.ledger.revision() == revBeforePickup + 2L
                            && channel.ledger.getCount(cobbleId) == 100L && channel.ledger.getCount(dirtId) == 15L
                            && channel.ledger.totalCount() == 115L,
                    passed, "the second tick picks up the remaining 36, discards the fully consumed drop and inserts them so cobblestone reaches 100 and the total 115");

            // ---------- pickup room is capped by the single free unit on a partial stack ----------
            for (int slot = 0; slot < 26; slot++) {
                be.items.set(slot, new ItemStack(Items.COBBLESTONE, 64));
            }
            be.items.set(26, new ItemStack(Items.COBBLESTONE, 63));
            long revBeforePartialRoom = channel.ledger.revision();
            ItemEntity smallDrop = new ItemEntity(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    new ItemStack(Items.COBBLESTONE, 10));
            if (!level.addFreshEntity(smallDrop)) {
                throw new AssertionError("small pickup drop was not added");
            }
            StorageInterfaceService.tick(be, manager);
            boolean fullSlotsOk = true;
            for (int slot = 1; slot <= 26; slot++) {
                fullSlotsOk &= be.items.get(slot).is(Items.COBBLESTONE) && be.items.get(slot).getCount() == 64;
            }
            passed = check(smallDrop.isAlive() && !smallDrop.isRemoved()
                            && smallDrop.getItem().is(Items.COBBLESTONE) && smallDrop.getItem().getCount() == 9
                            && be.items.get(0).isEmpty() && fullSlotsOk && bufferTotal(be) == 1664
                            && channel.ledger.revision() == revBeforePartialRoom + 1L
                            && channel.ledger.getCount(cobbleId) == 164L && channel.ledger.getCount(dirtId) == 15L
                            && channel.ledger.totalCount() == 179L,
                    passed, "with 26 full stacks and one 63/64 stack the pickup takes exactly one item to fill slot 26, leaves 9 on the ground, and the insert pass drains only slot 0 into the ledger");

            LOG.info("[interface-export-probe] interface export/pickup smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[interface-export-probe] interface export/pickup smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be != null) {
                    clearBuffer(be);
                }
                level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8), entity -> true)
                        .forEach(ItemEntity::discard);
                if (be != null) {
                    level.setBlock(pos, originalState, 3);
                }
                data.channels.remove(channelId);
                data.drives.remove(driveId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                if (nudged) {
                    nudgeChunkVisibility(level, chunkPos, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[interface-export-probe] interface export/pickup smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(originalState));
            } catch (Throwable cleanupFailure) {
                LOG.error("[interface-export-probe] interface export/pickup smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static int bufferTotal(BlackholeInterfaceBlockEntity be) {
        int total = 0;
        for (ItemStack stack : be.items) {
            total += stack.getCount();
        }
        return total;
    }

    private static boolean slotsAboveEmpty(BlackholeInterfaceBlockEntity be, int highestOccupied) {
        for (int slot = highestOccupied + 1; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT; slot++) {
            if (!be.items.get(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static void clearBuffer(BlackholeInterfaceBlockEntity be) {
        for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT; slot++) {
            be.items.set(slot, ItemStack.EMPTY);
        }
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
        LOG.info("[interface-export-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
