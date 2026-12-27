package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only smoke probe for the storage world-data schema (save/load and the SavedData
 * codec path): global type table, drive ledgers, channel metadata/access/whitelist/array binding,
 * mounted drive slots, content and meta revisions, drive mounts, known names and repair branches.
 * Pure in-memory data; never runs in production jars and never touches the live world data.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StorageDataPersistenceProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/storage-data-probe");
    private StorageDataPersistenceProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        int passed = 0;
        try {
            LOG.info("[storage-data-probe] storage world-data smoke begin");
            SuperbiaStorageData data = new SuperbiaStorageData();
            int diamondType = data.types.intern(new ItemStack(Items.DIAMOND));
            int logType = data.types.intern(new ItemStack(Items.OAK_LOG));
            int cobbleType = data.types.intern(new ItemStack(Items.COBBLESTONE));

            UUID driveA = UUID.randomUUID();
            UUID driveB = UUID.randomUUID();
            DriveLedger ledgerA = data.getOrCreateDrive(driveA, null);
            long addedDiamonds = ledgerA.add(diamondType, 100L);
            long addedLogs = ledgerA.add(logType, 5L);
            DriveLedger ledgerB = data.getOrCreateDrive(driveB, null);
            long addedDriveBDiamonds = ledgerB.add(diamondType, 7L);
            long addedCobble = ledgerB.add(cobbleType, 40L);
            if (addedDiamonds != 100L || addedLogs != 5L || addedDriveBDiamonds != 7L || addedCobble != 40L) {
                throw new AssertionError("sample ledger setup failed");
            }
            UUID arrayId = UUID.randomUUID();
            data.driveMounts.put(driveA, arrayId);
            data.driveMounts.put(driveB, arrayId);

            UUID owner = UUID.randomUUID();
            UUID friend = UUID.randomUUID();
            UUID friend2 = UUID.randomUUID();
            ChannelRecord channelA = data.createChannel(UUID.randomUUID(), "chan-public", owner);
            channelA.mode = AccessMode.PUBLIC;
            channelA.whitelist.add(friend);
            channelA.whitelist.add(friend2);
            channelA.boundArray = arrayId;
            if (!channelA.ledger.mount(0, ledgerA) || !channelA.ledger.mount(4, ledgerB)) {
                throw new AssertionError("sample channel mount failed");
            }
            channelA.metaRevision = 7L;
            ChannelRecord channelB = data.createChannel(UUID.randomUUID(), "chan-private", UUID.randomUUID());
            channelB.mode = AccessMode.PRIVATE;
            channelB.whitelist.add(friend);
            channelB.metaRevision = 2L;
            data.knownNames.put(owner, "OwnerOne");
            data.knownNames.put(friend, "FriendOne");

            CompoundTag saved = data.save();
            SuperbiaStorageData loaded = SuperbiaStorageData.load(saved);

            passed = check(loaded.types.size() == 3
                            && loaded.types.find(new ItemStack(Items.DIAMOND)) == diamondType
                            && loaded.types.find(new ItemStack(Items.OAK_LOG)) == logType
                            && loaded.types.find(new ItemStack(Items.COBBLESTONE)) == cobbleType
                            && loaded.types.descriptor(diamondType).is(Items.DIAMOND)
                            && loaded.types.descriptor(logType).is(Items.OAK_LOG)
                            && loaded.types.descriptor(cobbleType).is(Items.COBBLESTONE),
                    passed, "type table ids and descriptors round-trip through save/load");

            DriveLedger loadedA = loaded.findDrive(driveA);
            DriveLedger loadedB = loaded.findDrive(driveB);
            passed = check(loaded.drives.size() == 2 && loadedA != null && loadedB != null
                            && loadedA.id().equals(driveA) && loadedB.id().equals(driveB)
                            && loadedA.get(diamondType) == 100L && loadedA.get(logType) == 5L
                            && loadedA.typeCount() == 2 && loadedA.totalCount() == 105L
                            && loadedA.hasType(diamondType) && !loadedA.hasType(cobbleType)
                            && loadedB.get(diamondType) == 7L && loadedB.get(cobbleType) == 40L
                            && loadedB.typeCount() == 2 && loadedB.totalCount() == 47L
                            && loadedA.revision() == ledgerA.revision()
                            && loadedB.revision() == ledgerB.revision(),
                    passed, "drive ledgers round-trip ids, per-type counts, totals, types and revisions");

            ChannelRecord loadedChannelA = loaded.findChannel(channelA.id);
            ChannelRecord loadedChannelB = loaded.findChannel(channelB.id);
            passed = check(loaded.channels.size() == 2 && loadedChannelA != null && loadedChannelB != null
                            && "chan-public".equals(loadedChannelA.name)
                            && owner.equals(loadedChannelA.owner)
                            && loadedChannelA.mode == AccessMode.PUBLIC
                            && loadedChannelA.whitelist.equals(channelA.whitelist)
                            && List.copyOf(loadedChannelA.whitelist).equals(List.of(friend, friend2))
                            && arrayId.equals(loadedChannelA.boundArray)
                            && loadedChannelA.metaRevision == 7L,
                    passed, "channel name, owner, access mode, ordered whitelist, bound array and meta revision round-trip");

            passed = check(loadedChannelA.ledger.driveCount() == 2
                            && loadedChannelA.ledger.driveAt(0) != null
                            && driveA.equals(loadedChannelA.ledger.driveAt(0).id())
                            && loadedChannelA.ledger.driveAt(4) != null
                            && driveB.equals(loadedChannelA.ledger.driveAt(4).id())
                            && loadedChannelA.ledger.driveAt(1) == null
                            && loadedChannelA.ledger.getCount(diamondType) == 107L
                            && loadedChannelA.ledger.getCount(logType) == 5L
                            && loadedChannelA.ledger.getCount(cobbleType) == 40L
                            && loadedChannelA.ledger.typeCount() == 3
                            && loadedChannelA.ledger.totalCount() == 152L
                            && loadedChannelA.ledger.revision() == channelA.ledger.revision()
                            && loadedChannelA.ledger.revision() == 2L,
                    passed, "channel ledger round-trips mounted slots, aggregates, type counts and content revision");

            passed = check("chan-private".equals(loadedChannelB.name)
                            && loadedChannelB.mode == AccessMode.PRIVATE
                            && loadedChannelB.whitelist.size() == 1
                            && loadedChannelB.whitelist.contains(friend)
                            && loadedChannelB.boundArray == null
                            && loadedChannelB.metaRevision == 2L
                            && loadedChannelB.ledger.driveCount() == 0
                            && loadedChannelB.ledger.totalCount() == 0L
                            && loadedChannelB.ledger.typeCount() == 0
                            && loadedChannelB.ledger.revision() == 0L,
                    passed, "private unbound empty channel round-trips without fabricating drives, counts or revisions");

            passed = check(loaded.driveMounts.equals(Map.of(driveA, arrayId, driveB, arrayId))
                            && loaded.knownNames.equals(Map.of(owner, "OwnerOne", friend, "FriendOne")),
                    passed, "drive-to-array mounts and known player names round-trip");

            CompoundTag reSaved = loaded.save();
            passed = check(reSaved.equals(saved), passed,
                    "loaded storage data re-saves to an identical tag");

            CompoundTag codecTag = (CompoundTag) SuperbiaStorageData.CODEC
                    .encodeStart(NbtOps.INSTANCE, data).getOrThrow();
            SuperbiaStorageData codecDecoded = SuperbiaStorageData.CODEC
                    .parse(NbtOps.INSTANCE, codecTag).getOrThrow();
            passed = check(codecTag.equals(saved) && codecDecoded.save().equals(saved),
                    passed, "SavedData CODEC encode/decode matches the direct save/load path");

            SuperbiaStorageData empty = SuperbiaStorageData.load(new CompoundTag());
            passed = check(empty.types.size() == 0 && empty.drives.isEmpty() && empty.channels.isEmpty()
                            && empty.driveMounts.isEmpty() && empty.knownNames.isEmpty(),
                    passed, "an empty tag loads as empty storage data without throwing");

            // Repair: a channel slot referencing a drive absent from the Drives list.
            SuperbiaStorageData missingDriveData = new SuperbiaStorageData();
            UUID ghostDrive = UUID.randomUUID();
            ChannelRecord ghostChannel = missingDriveData.createChannel(UUID.randomUUID(), "ghost", owner);
            if (!ghostChannel.ledger.mount(0, new DriveLedger(ghostDrive))) {
                throw new AssertionError("ghost channel mount failed");
            }
            SuperbiaStorageData missingLoaded = SuperbiaStorageData.load(missingDriveData.save());
            ChannelRecord missingLoadedChannel = missingLoaded.findChannel(ghostChannel.id);
            DriveLedger recreatedGhost = missingLoaded.findDrive(ghostDrive);
            passed = check(missingLoaded.drives.size() == 1 && recreatedGhost != null
                            && recreatedGhost.totalCount() == 0L && recreatedGhost.typeCount() == 0
                            && missingLoadedChannel != null && missingLoadedChannel.ledger.driveCount() == 1
                            && missingLoadedChannel.ledger.driveAt(0) != null
                            && ghostDrive.equals(missingLoadedChannel.ledger.driveAt(0).id()),
                    passed, "a channel slot referencing an unknown drive repairs by creating an empty ledger");

            // Repair: the same drive mounted in two channels is removed from the second channel.
            SuperbiaStorageData duplicateData = new SuperbiaStorageData();
            int dupType = duplicateData.types.intern(new ItemStack(Items.EMERALD));
            UUID sharedDrive = UUID.randomUUID();
            DriveLedger sharedLedger = duplicateData.getOrCreateDrive(sharedDrive, null);
            sharedLedger.add(dupType, 9L);
            ChannelRecord firstChannel = duplicateData.createChannel(UUID.randomUUID(), "first", owner);
            ChannelRecord secondChannel = duplicateData.createChannel(UUID.randomUUID(), "second", owner);
            if (!firstChannel.ledger.mount(0, sharedLedger) || !secondChannel.ledger.mount(3, sharedLedger)) {
                throw new AssertionError("duplicate-mount setup failed");
            }
            SuperbiaStorageData duplicateLoaded = SuperbiaStorageData.load(duplicateData.save());
            ChannelRecord loadedFirst = duplicateLoaded.findChannel(firstChannel.id);
            ChannelRecord loadedSecond = duplicateLoaded.findChannel(secondChannel.id);
            DriveLedger loadedShared = duplicateLoaded.findDrive(sharedDrive);
            passed = check(loadedFirst != null && loadedSecond != null && loadedShared != null
                            && loadedFirst.ledger.driveAt(0) != null
                            && sharedDrive.equals(loadedFirst.ledger.driveAt(0).id())
                            && loadedFirst.ledger.totalCount() == 9L
                            && loadedSecond.ledger.driveAt(3) == null
                            && loadedSecond.ledger.totalCount() == 0L
                            && loadedShared.totalCount() == 9L && loadedShared.get(dupType) == 9L,
                    passed, "a drive listed in two channels is kept in the first and unmounted from the second on load");

            LOG.info("[storage-data-probe] storage world-data smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[storage-data-probe] storage world-data smoke FAIL after assertions={}", passed, failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[storage-data-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
