package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ChannelRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/** Development-only integration-server smoke probe for the drive-array world-data path. */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StorageRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/storage-probe");
    private StorageRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        ServerLevel level = event.getServer().overworld();
        BlockPos pos = new BlockPos(340, 120, 340);
        StorageManager manager = StorageManager.get(event.getServer());
        int passed = 0;
        UUID driveA = null;
        UUID driveB = null;
        UUID channelId = UUID.randomUUID();
        DriveArrayBlockEntity live = null;
        try {
            LOG.info("[storage-probe] drive-array smoke begin at {}", pos);
            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity be)) {
                throw new AssertionError("array BE not created");
            }
            live = be;
            manager.onArrayLoaded(be);
            passed = check(be.initialized && manager.loadedArrays().get(be.arrayId) == be,
                    passed, "array loaded/reconciled and registered");

            StorageFeedback first = StorageBayService.trySetBaySlot(be, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveA = be.drives.get(0).get(ModDataComponents.DRIVE_ID.get());
            passed = check(first == StorageFeedback.OK && driveA != null
                            && manager.data().drives.containsKey(driveA)
                            && be.arrayId.equals(manager.data().driveMounts.get(driveA)),
                    passed, "drive slot write created ledger and claim");

            ChannelRecord channel = manager.data().createChannel(channelId, "probe-array",
                    UUID.nameUUIDFromBytes("superbia-storage-probe".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            StorageFeedback mount = manager.mountChannel(be, channel);
            passed = check(mount == StorageFeedback.OK && channelId.equals(be.boundChannel)
                            && be.arrayId.equals(channel.boundArray)
                            && channel.ledger.driveAt(0) != null,
                    passed, "channel mount binds both sides and ledger");

            StorageFeedback second = StorageBayService.trySetBaySlot(be, 1,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            driveB = be.drives.get(1).get(ModDataComponents.DRIVE_ID.get());
            passed = check(second == StorageFeedback.OK && driveB != null
                            && channel.ledger.driveAt(1) != null
                            && manager.data().driveMounts.get(driveB) != null,
                    passed, "second drive accepted by bound channel");

            StorageFeedback removed = StorageBayService.trySetBaySlot(be, 0, ItemStack.EMPTY);
            passed = check(removed == StorageFeedback.OK && be.drives.get(0).isEmpty()
                            && channel.ledger.driveAt(0) == null
                            && !manager.data().driveMounts.containsKey(driveA),
                    passed, "drive removal unmounts and releases claim");

            ItemStack drop = manager.onArrayBroken(be);
            ArrayDriveContents carried = drop.get(ModDataComponents.ARRAY_DRIVES.get());
            passed = check(drop.is(DriveArrayRegistrations.ITEM.get())
                            && channelId.equals(drop.get(ModDataComponents.ARRAY_CHANNEL.get()))
                            && channel.boundArray == null && be.boundChannel == null
                            && carried != null && carried.entries().size() == 1
                            && driveB.equals(carried.entries().get(0).stack().get(ModDataComponents.DRIVE_ID.get())),
                    passed, "array breakup releases channel and carries remaining drive");
            passed = check(!manager.loadedArrays().containsValue(be) && be.broken
                            && manager.data().driveMounts.values().stream().noneMatch(be.arrayId::equals),
                    passed, "broken array is unregistered with no claims left");
            LOG.info("[storage-probe] drive-array smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[storage-probe] drive-array smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (live != null && !live.broken) {
                    manager.onArrayBroken(live);
                }
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos).inflate(4), e -> true)
                        .forEach(e -> {
                            if (e instanceof net.minecraft.world.entity.item.ItemEntity) e.discard();
                        });
                manager.data().channels.remove(channelId);
                UUID cleanupArrayId = live == null ? null : live.arrayId;
                manager.data().driveMounts.values().removeIf(v -> v != null && cleanupArrayId != null && v.equals(cleanupArrayId));
                if (driveA != null) manager.data().drives.remove(driveA);
                if (driveB != null) manager.data().drives.remove(driveB);
                if (live != null) manager.loadedArrays().remove(live.arrayId, live);
                manager.data().markDirty();
                LOG.info("[storage-probe] drive-array smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[storage-probe] drive-array smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[storage-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
