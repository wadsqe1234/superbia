package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceItemResourceHandler;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.TypeTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the black-hole interface: binding cache,
 * insert/extract passes, filters, auto-pickup and the transactional item resource capability.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class InterfaceRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/interface-probe");
    private static final int FORCED_CHUNK_X = 21;
    private static final int FORCED_CHUNK_Z = 21;
    private static MinecraftServer pendingServer;
    private static int startTick;
    private static boolean completed;
    private InterfaceRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS || pendingServer != null || completed) return;
        MinecraftServer server = event.getServer();
        pendingServer = server;
        startTick = server.getTickCount();
        boolean forced = server.overworld().setChunkForced(FORCED_CHUNK_X, FORCED_CHUNK_Z, true);
        LOG.info("[interface-probe] forcing chunk ({},{}) for entity pickup: {} (startTick={})",
                FORCED_CHUNK_X, FORCED_CHUNK_Z, forced, startTick);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!DevFlags.DEBUG_TOOLS || pendingServer == null) return;
        if (event.getServer() != pendingServer || event.getServer().getTickCount() < startTick + 10) return;
        MinecraftServer server = pendingServer;
        pendingServer = null;
        completed = true;
        runProbe(server);
    }

    private static void runProbe(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos ifacePos = new BlockPos(350, 120, 350);
        BlockPos arrayPos = new BlockPos(348, 120, 350);
        StorageManager manager = StorageManager.get(server);
        ListTag savedTypes = manager.data().types.save();
        UUID owner = UUID.nameUUIDFromBytes("superbia-interface-owner".getBytes(StandardCharsets.UTF_8));
        UUID stranger = UUID.nameUUIDFromBytes("superbia-interface-stranger".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        int passed = 0;
        UUID driveId = null;
        DriveArrayBlockEntity array = null;
        BlackholeInterfaceBlockEntity iface = null;
        ItemEntity goldDrop = null;
        try {
            LOG.info("[interface-probe] interface smoke begin at {} array at {}", ifacePos, arrayPos);
            level.setBlock(arrayPos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(arrayPos) instanceof DriveArrayBlockEntity arrayBe)) {
                throw new AssertionError("array BE not created");
            }
            array = arrayBe;
            manager.onArrayLoaded(arrayBe);
            StorageFeedback slot = StorageBayService.trySetBaySlot(arrayBe, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveId = arrayBe.drives.get(0).get(ModDataComponents.DRIVE_ID.get());
            ChannelRecord channel = manager.data().createChannel(channelId, "probe-interface", owner);
            StorageFeedback mount = manager.mountChannel(arrayBe, channel);
            if (slot != StorageFeedback.OK || mount != StorageFeedback.OK || driveId == null) {
                throw new AssertionError("probe setup failed: slot=" + slot + " mount=" + mount);
            }

            level.setBlock(ifacePos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(ifacePos) instanceof BlackholeInterfaceBlockEntity be)) {
                throw new AssertionError("interface BE not created");
            }
            iface = be;
            be.boundChannel = channelId;
            be.boundBy = owner;
            be.owner = owner;
            be.mode = BlackholeInterfaceBlockEntity.MODE_INSERT;
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_BLACKLIST;
            be.filters.clear();
            be.tagFilters.clear();
            be.autoPickup = false;
            be.setChanged();

            StorageInterfaceService.tick(be, manager);
            passed = check(be.lastBindingActive && "probe-interface".equals(be.boundChannelName),
                    passed, "interface binding resolves, caches channel name and reports active");

            be.items.set(0, new ItemStack(Items.DIRT, 10));
            StorageInterfaceService.tick(be, manager);
            int dirtId = manager.data().types.find(new ItemStack(Items.DIRT));
            passed = check(be.items.get(0).isEmpty() && dirtId >= 0
                            && channel.ledger.getCount(dirtId) == 10L
                            && channel.ledger.totalCount() == 10L,
                    passed, "insert pass moves buffer stack into channel ledger");

            be.filters.add(new ItemStack(Items.DIRT));
            be.items.set(1, new ItemStack(Items.DIRT, 5));
            StorageInterfaceService.tick(be, manager);
            passed = check(!StorageInterfaceService.passesFilter(be, new ItemStack(Items.DIRT))
                            && StorageInterfaceService.passesFilter(be, new ItemStack(Items.STONE))
                            && be.items.get(1).getCount() == 5
                            && channel.ledger.totalCount() == 10L,
                    passed, "blacklist filter blocks listed item from insert pass");

            be.filters.clear();
            be.filters.add(new ItemStack(Items.STONE));
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_WHITELIST;
            be.items.set(2, new ItemStack(Items.STONE, 3));
            StorageInterfaceService.tick(be, manager);
            int stoneId = manager.data().types.find(new ItemStack(Items.STONE));
            passed = check(stoneId >= 0 && be.items.get(2).isEmpty()
                            && channel.ledger.getCount(stoneId) == 3L
                            && be.items.get(1).getCount() == 5
                            && channel.ledger.totalCount() == 13L,
                    passed, "whitelist filter inserts listed item and keeps unlisted item in buffer");

            be.filters.clear();
            be.filterMode = BlackholeInterfaceBlockEntity.FILTER_BLACKLIST;
            InterfaceItemResourceHandler handler = be.getResourceHandler();
            ItemResource stone = ItemResource.of(Items.STONE);
            ItemResource dirt = ItemResource.of(Items.DIRT);
            int blockedExtract;
            try (Transaction tx = Transaction.openRoot()) {
                blockedExtract = handler.extract(1, dirt, 2, tx);
                tx.commit();
            }
            passed = check(blockedExtract == 0 && be.items.get(1).getCount() == 5
                            && handler.isValid(0, stone) && handler.getCapacityAsLong(0, stone) == 64L
                            && !handler.isValid(0, ItemResource.EMPTY),
                    passed, "resource handler exposes capacity and rejects extraction while insert mode");

            int offer;
            boolean inside;
            try (Transaction tx = Transaction.openRoot()) {
                offer = handler.insert(0, stone, 5, tx);
                inside = be.items.get(0).getCount() == 5;
            }
            passed = check(offer == 5 && inside && be.items.get(0).isEmpty(),
                    passed, "resource handler insert rolls back when transaction aborts");

            int committed;
            try (Transaction tx = Transaction.openRoot()) {
                committed = handler.insert(0, stone, 7, tx);
                tx.commit();
            }
            passed = check(committed == 7 && be.items.get(0).getCount() == 7
                            && handler.getAmountAsLong(0) == 7L && handler.getResource(0).equals(stone),
                    passed, "resource handler insert commits into the backing slot");

            be.boundBy = stranger;
            be.items.set(3, new ItemStack(Items.COBBLESTONE, 4));
            StorageInterfaceService.tick(be, manager);
            passed = check(!be.lastBindingActive
                            && be.items.get(0).getCount() == 7 && be.items.get(1).getCount() == 5
                            && be.items.get(3).getCount() == 4 && channel.ledger.totalCount() == 13L,
                    passed, "private channel denies outsider binding and leaves buffer untouched");

            be.boundBy = owner;
            StorageInterfaceService.tick(be, manager);
            int cobbleId = manager.data().types.find(new ItemStack(Items.COBBLESTONE));
            passed = check(be.lastBindingActive && be.items.get(0).isEmpty() && be.items.get(1).isEmpty()
                            && be.items.get(3).isEmpty()
                            && channel.ledger.getCount(stoneId) == 10L
                            && channel.ledger.getCount(dirtId) == 15L
                            && channel.ledger.getCount(cobbleId) == 4L
                            && channel.ledger.totalCount() == 29L,
                    passed, "restored owner binding resumes insert and aggregates counts");

            be.mode = BlackholeInterfaceBlockEntity.MODE_EXTRACT;
            be.bumpInfoVersion();
            be.setChanged();
            StorageInterfaceService.tick(be, manager);
            passed = check(channel.ledger.totalCount() == 0L && totalItems(be) == 29
                            && be.items.get(0).is(Items.DIRT) && be.items.get(0).getCount() == 15
                            && be.items.get(1).is(Items.STONE) && be.items.get(1).getCount() == 10
                            && be.items.get(2).is(Items.COBBLESTONE) && be.items.get(2).getCount() == 4,
                    passed, "extract pass moves matching channel types into the 27-slot buffer");

            boolean validInExtract = handler.isValid(0, stone);
            int rejectedInsert;
            try (Transaction tx = Transaction.openRoot()) {
                rejectedInsert = handler.insert(3, stone, 3, tx);
                tx.commit();
            }
            passed = check(!validInExtract && rejectedInsert == 0 && totalItems(be) == 29
                            && be.items.get(3).isEmpty(),
                    passed, "resource handler rejects insertion while extract mode");

            int stoneSlot = -1;
            for (int i = 0; i < BlackholeInterfaceBlockEntity.SLOT_COUNT; i++) {
                if (be.items.get(i).is(Items.STONE)) {
                    stoneSlot = i;
                    break;
                }
            }
            if (stoneSlot < 0) {
                throw new AssertionError("stone slot not found after extraction");
            }
            int extracted;
            boolean insideExtract;
            try (Transaction tx = Transaction.openRoot()) {
                extracted = handler.extract(stoneSlot, stone, 4, tx);
                insideExtract = be.items.get(stoneSlot).getCount() == 6;
            }
            passed = check(extracted == 4 && insideExtract && be.items.get(stoneSlot).getCount() == 10
                            && totalItems(be) == 29,
                    passed, "resource handler extract rolls back when transaction aborts");

            int extractedCommitted;
            try (Transaction tx = Transaction.openRoot()) {
                extractedCommitted = handler.extract(stoneSlot, stone, 6, tx);
                tx.commit();
            }
            passed = check(extractedCommitted == 6 && be.items.get(stoneSlot).getCount() == 4
                            && totalItems(be) == 23 && handler.getAmountAsLong(stoneSlot) == 4L,
                    passed, "resource handler extract commits from the backing slot");

            for (int i = 0; i < BlackholeInterfaceBlockEntity.SLOT_COUNT; i++) {
                be.items.set(i, ItemStack.EMPTY);
            }
            be.mode = BlackholeInterfaceBlockEntity.MODE_INSERT;
            be.autoPickup = true;
            be.pickupRadius = 2;
            be.filters.clear();
            be.bumpInfoVersion();
            be.setChanged();
            ChunkPos ifaceChunk = ChunkPos.containing(ifacePos);
            nudgeChunkVisibility(level, ifaceChunk, FullChunkStatus.ENTITY_TICKING);
            // Remove any item drops left behind by earlier interrupted probe runs before spawning ours.
            level.getEntitiesOfClass(ItemEntity.class, new AABB(ifacePos).inflate(8), entity -> true)
                    .forEach(ItemEntity::discard);
            boolean ticking = level.isPositionEntityTicking(ifacePos);
            boolean loadedTicking = level.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(ifacePos));
            long pack = ChunkPos.pack(ifacePos);
            var distanceManager = level.getChunkSource().chunkMap.getDistanceManager();
            boolean forcedNow = level.getChunkSource().getForceLoadedChunks().contains(pack);
            int simLevel = distanceManager.getChunkLevel(pack, true);
            int loadLevel = distanceManager.getChunkLevel(pack, false);
            boolean inRange = distanceManager.inEntityTickingRange(pack);
            ItemEntity ironDrop = new ItemEntity(level, ifacePos.getX() + 0.5, ifacePos.getY() + 0.5,
                    ifacePos.getZ() + 0.5, new ItemStack(Items.IRON_INGOT, 5));
            boolean added = level.addFreshEntity(ironDrop);
            StorageInterfaceService.tick(be, manager);
            int ironId = manager.data().types.find(new ItemStack(Items.IRON_INGOT));
            int visible = level.getEntitiesOfClass(ItemEntity.class, new AABB(ifacePos).inflate(3), e -> true).size();
            boolean inLookup = level.getEntities().get(ironDrop.getUUID()) != null;
            LOG.info("[interface-probe] auto-pickup diag ticking={} loadedTicking={} forcedNow={} simLevel={} loadLevel={} inRange={} added={} removed={} visible={} inLookup={} dropCount={} dropPos={} buffer={} slot0={} ironId={} ledgerIron={} ledgerTotal={} typesSize={}",
                    ticking, loadedTicking, forcedNow, simLevel, loadLevel, inRange,
                    added, ironDrop.isRemoved(), visible, inLookup,
                    ironDrop.getItem().getCount(), ironDrop.position(),
                    totalItems(be), be.items.get(0), ironId,
                    ironId >= 0 ? channel.ledger.getCount(ironId) : -1L,
                    channel.ledger.totalCount(), manager.data().types.size());
            passed = check(ironDrop.isRemoved() && totalItems(be) == 0
                            && ironId >= 0 && channel.ledger.getCount(ironId) == 5L
                            && channel.ledger.totalCount() == 5L,
                    passed, "auto-pickup pulls a matching drop into buffer and inserts it same tick");

            be.filters.add(new ItemStack(Items.GOLD_INGOT));
            goldDrop = new ItemEntity(level, ifacePos.getX() + 0.6, ifacePos.getY() + 0.5,
                    ifacePos.getZ() + 0.6, new ItemStack(Items.GOLD_INGOT, 3));
            level.addFreshEntity(goldDrop);
            StorageInterfaceService.tick(be, manager);
            passed = check(!goldDrop.isRemoved() && goldDrop.getItem().is(Items.GOLD_INGOT)
                            && goldDrop.getItem().getCount() == 3
                            && totalItems(be) == 0 && channel.ledger.totalCount() == 5L,
                    passed, "auto-pickup skips blacklisted drop and leaves it in the world");
            goldDrop.discard();
            goldDrop = null;
            LOG.info("[interface-probe] interface smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[interface-probe] interface smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (goldDrop != null) {
                    goldDrop.discard();
                }
                level.getEntitiesOfClass(ItemEntity.class, new AABB(ifacePos).inflate(8), entity -> true)
                        .forEach(ItemEntity::discard);
                if (iface != null) {
                    iface.clearContent();
                    level.setBlock(ifacePos, Blocks.AIR.defaultBlockState(), 3);
                }
                if (array != null && !array.broken) {
                    manager.onArrayBroken(array);
                }
                level.setBlock(arrayPos, Blocks.AIR.defaultBlockState(), 3);
                level.getEntitiesOfClass(ItemEntity.class, new AABB(arrayPos).inflate(8), entity -> true)
                        .forEach(ItemEntity::discard);
                manager.data().channels.remove(channelId);
                UUID cleanupArrayId = array == null ? null : array.arrayId;
                manager.data().driveMounts.values()
                        .removeIf(v -> v != null && cleanupArrayId != null && v.equals(cleanupArrayId));
                if (driveId != null) {
                    manager.data().drives.remove(driveId);
                }
                if (array != null) {
                    manager.loadedArrays().remove(array.arrayId, array);
                }
                manager.data().types = TypeTable.load(savedTypes);
                manager.data().markDirty();
                level.setChunkForced(FORCED_CHUNK_X, FORCED_CHUNK_Z, false);
                nudgeChunkVisibility(level, new ChunkPos(FORCED_CHUNK_X, FORCED_CHUNK_Z),
                        FullChunkStatus.INACCESSIBLE);
                LOG.info("[interface-probe] interface smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[interface-probe] interface smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static int totalItems(BlackholeInterfaceBlockEntity be) {
        int total = 0;
        for (ItemStack stack : be.items) {
            total += stack.getCount();
        }
        return total;
    }

    /**
     * Test scaffolding: the headless dedicated server has no players, so the chunk holding the probe
     * has no entity-ticking chunk visibility even though its forced ticket is active. Nudge the
     * entity section visibility directly through the public PersistentEntitySectionManager API.
     */
    @SuppressWarnings("unchecked")
    private static void nudgeChunkVisibility(ServerLevel level, ChunkPos pos, FullChunkStatus status) {
        try {
            java.lang.reflect.Field field = ServerLevel.class.getDeclaredField("entityManager");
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
        LOG.info("[interface-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
