package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for real block destruction drops:
 * interface preRemove buffer drops + loot-table block item, reader loot-table drop, and drive
 * array breakup drop carrying channel/drive transport components while releasing the channel
 * and the drive claim. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BlockBreakDropsRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/break-drops-probe");
    private BlockBreakDropsRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        ServerLevel level = event.getServer().overworld();
        StorageManager manager = StorageManager.get(event.getServer());
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        BlockPos interfacePos = new BlockPos(488, 140, 488);
        BlockPos arrayPos = new BlockPos(490, 140, 488);
        BlockPos readerPos = new BlockPos(492, 140, 488);
        ChunkPos chunk = new ChunkPos(488 >> 4, 488 >> 4);
        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        originals.put(interfacePos, level.getBlockState(interfacePos));
        originals.put(arrayPos, level.getBlockState(arrayPos));
        originals.put(readerPos, level.getBlockState(readerPos));
        UUID channelId = UUID.randomUUID();
        UUID driveId = null;
        UUID arrayId = null;
        boolean nudged = false;
        int passed = 0;
        try {
            LOG.info("[break-drops-probe] block break drops smoke begin at {}", interfacePos);
            nudgeChunkVisibility(level, chunk, FullChunkStatus.ENTITY_TICKING);
            nudged = true;

            // ---------- interface: buffer drops + loot-table block item ----------
            level.setBlock(interfacePos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(interfacePos) instanceof BlackholeInterfaceBlockEntity iface)) {
                throw new AssertionError("interface BE not created");
            }
            iface.items.set(0, new ItemStack(Items.DIAMOND, 7));
            iface.items.set(3, new ItemStack(Items.OAK_LOG, 64));
            boolean destroyedIface = level.destroyBlock(interfacePos, true);
            Map<Item, Integer> ifaceDrops = countDrops(level, new AABB(interfacePos).inflate(3));
            passed = check(destroyedIface && level.getBlockState(interfacePos).isAir()
                            && level.getBlockEntity(interfacePos) == null
                            && ifaceDrops.getOrDefault(Items.DIAMOND, 0) == 7
                            && ifaceDrops.getOrDefault(Items.OAK_LOG, 0) == 64
                            && ifaceDrops.getOrDefault(InterfaceRegistrations.ITEM.get(), 0) == 1
                            && ifaceDrops.size() == 3,
                    passed, "destroying the interface drops its 27-slot buffer contents and one block item from the loot table");
            discardDrops(level, new AABB(interfacePos).inflate(3));

            // ---------- reader: loot-table block item ----------
            level.setBlock(readerPos, ReaderRegistrations.BLOCK.get().defaultBlockState(), 3);
            boolean destroyedReader = level.destroyBlock(readerPos, true);
            Map<Item, Integer> readerDrops = countDrops(level, new AABB(readerPos).inflate(3));
            passed = check(destroyedReader && level.getBlockState(readerPos).isAir()
                            && level.getBlockEntity(readerPos) == null
                            && readerDrops.getOrDefault(ReaderRegistrations.ITEM.get(), 0) == 1
                            && readerDrops.size() == 1,
                    passed, "destroying the wall reader drops exactly one reader block item from its loot table");
            discardDrops(level, new AABB(readerPos).inflate(3));

            // ---------- drive array: custom breakup drop with transport components ----------
            level.setBlock(arrayPos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(arrayPos) instanceof DriveArrayBlockEntity array)) {
                throw new AssertionError("array BE not created");
            }
            manager.onArrayLoaded(array);
            StorageFeedback write = StorageBayService.trySetBaySlot(array, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveId = array.drives.get(0).get(ModDataComponents.DRIVE_ID.get());
            ChannelRecord channel = data.createChannel(channelId, "break-chan",
                    UUID.nameUUIDFromBytes("superbia-break-owner".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            channel.mode = AccessMode.PRIVATE;
            StorageFeedback mount = manager.mountChannel(array, channel);
            arrayId = array.arrayId;
            if (write != StorageFeedback.OK || mount != StorageFeedback.OK || driveId == null) {
                throw new AssertionError("array setup failed: write=" + write + " mount=" + mount);
            }
            boolean destroyedArray = level.destroyBlock(arrayPos, true);
            Map<Item, Integer> arrayDrops = countDrops(level, new AABB(arrayPos).inflate(3));
            ItemStack carried = null;
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(arrayPos).inflate(3), Entity::isAlive)) {
                if (drop.getItem().is(DriveArrayRegistrations.ITEM.get())) {
                    carried = drop.getItem();
                }
            }
            ArrayDriveContents contents = carried == null ? null
                    : carried.get(ModDataComponents.ARRAY_DRIVES.get());
            boolean carriedOk = contents != null && contents.entries().size() == 1
                    && driveId.equals(contents.entries().get(0).stack().get(ModDataComponents.DRIVE_ID.get()))
                    && carried.get(ModDataComponents.ARRAY_CHANNEL.get()) != null
                    && channelId.equals(carried.get(ModDataComponents.ARRAY_CHANNEL.get()))
                    && "break-chan".equals(carried.get(ModDataComponents.ARRAY_CHANNEL_NAME.get()));
            passed = check(destroyedArray && level.getBlockState(arrayPos).isAir()
                            && level.getBlockEntity(arrayPos) == null
                            && arrayDrops.getOrDefault(DriveArrayRegistrations.ITEM.get(), 0) == 1
                            && arrayDrops.size() == 1 && carriedOk
                            && channel.boundArray == null
                            && !manager.loadedArrays().containsValue(array)
                            && !data.driveMounts.containsKey(driveId),
                    passed, "destroying a bound array drops one array item carrying the channel and drive components and releases channel/claim");
            discardDrops(level, new AABB(arrayPos).inflate(3));
            LOG.info("[break-drops-probe] block break drops smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[break-drops-probe] block break drops smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                discardDrops(level, new AABB(interfacePos).inflate(4));
                discardDrops(level, new AABB(arrayPos).inflate(4));
                discardDrops(level, new AABB(readerPos).inflate(4));
                data.channels.remove(channelId);
                if (driveId != null) {
                    data.drives.remove(driveId);
                    data.driveMounts.remove(driveId);
                }
                UUID cleanupArrayId = arrayId;
                if (cleanupArrayId != null) {
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                }
                for (Map.Entry<BlockPos, BlockState> entry : originals.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), 3);
                }
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                if (nudged) {
                    nudgeChunkVisibility(level, chunk, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[break-drops-probe] block break drops smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[break-drops-probe] block break drops smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static Map<Item, Integer> countDrops(ServerLevel level, AABB box) {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive)) {
            ItemStack stack = drop.getItem();
            if (!stack.isEmpty()) {
                counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    private static void discardDrops(ServerLevel level, AABB box) {
        level.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive).forEach(ItemEntity::discard);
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
        LOG.info("[break-drops-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
