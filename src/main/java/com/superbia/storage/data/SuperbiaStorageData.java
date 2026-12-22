package com.superbia.storage.data;

import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.LedgerCodec;
import com.superbia.storage.core.LedgerCodecException;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * World-level storage data saved as {@code data/superbia_storage.dat} (schema version 1).
 *
 * <p>Holds the global type table, every drive ledger keyed by drive UUID, every channel record,
 * drive-to-array claims and cached player names. All access is on the server main thread;
 * {@link #save(CompoundTag, HolderLookup.Provider)} builds the tag synchronously without side effects.</p>
 */
public class SuperbiaStorageData extends SavedData {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-storage");

    public static final int SCHEMA_VERSION = 1;
    public static final String FILE_NAME = "superbia_storage";

    public static final SavedData.Factory<SuperbiaStorageData> FACTORY =
            new SavedData.Factory<>(SuperbiaStorageData::new, SuperbiaStorageData::load);

    public TypeTable types = new TypeTable();
    public final Map<UUID, DriveLedger> drives = new LinkedHashMap<>();
    public final Map<UUID, ChannelRecord> channels = new LinkedHashMap<>();
    /** Drive UUID -> array UUID that physically holds the drive (bound or unbound arrays). */
    public final Map<UUID, UUID> driveMounts = new LinkedHashMap<>();
    /** Display-name cache for channel owners and whitelisted players. */
    public final Map<UUID, String> knownNames = new LinkedHashMap<>();

    // ------------------------------------------------------------------ accessors

    public DriveLedger findDrive(UUID id) {
        return id == null ? null : this.drives.get(id);
    }

    /** Returns the ledger for {@code id}, creating an empty one when absent; sets {@code created[0]} if provided. */
    public DriveLedger getOrCreateDrive(UUID id, boolean[] created) {
        DriveLedger existing = this.drives.get(id);
        if (existing != null) {
            return existing;
        }
        DriveLedger fresh = new DriveLedger(id);
        this.drives.put(id, fresh);
        if (created != null && created.length > 0) {
            created[0] = true;
        }
        markDirty();
        return fresh;
    }

    public void putDrive(DriveLedger ledger) {
        this.drives.put(ledger.id(), ledger);
        markDirty();
    }

    public ChannelRecord findChannel(UUID id) {
        return id == null ? null : this.channels.get(id);
    }

    public ChannelRecord createChannel(UUID id, String name, UUID owner) {
        ChannelRecord record = new ChannelRecord(id, name, owner);
        this.channels.put(id, record);
        markDirty();
        return record;
    }

    public ChannelRecord removeChannel(UUID id) {
        ChannelRecord removed = this.channels.remove(id);
        if (removed != null) {
            markDirty();
        }
        return removed;
    }

    public void markDirty() {
        setDirty();
    }

    /** Occupied drive slots of a channel in ascending order. */
    public List<Integer> driveSlots(ChannelRecord channel) {
        List<Integer> slots = new ArrayList<>();
        if (channel == null) {
            return slots;
        }
        for (int s = 0; s < ChannelLedger.SLOTS; s++) {
            if (channel.ledger.driveAt(s) != null) {
                slots.add(s);
            }
        }
        return slots;
    }

    // ------------------------------------------------------------------ serialisation

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("SchemaVersion", SCHEMA_VERSION);
        tag.put("Types", this.types.save(registries));

        ListTag drivesList = new ListTag();
        for (DriveLedger ledger : this.drives.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", ledger.id());
            entry.putByteArray("Data", LedgerCodec.encode(ledger));
            entry.putInt("TypeCount", ledger.typeCount());
            entry.putLong("TotalCount", ledger.totalCount());
            drivesList.add(entry);
        }
        tag.put("Drives", drivesList);

        ListTag channelsList = new ListTag();
        for (ChannelRecord channel : this.channels.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", channel.id);
            entry.putString("Name", channel.name);
            entry.putUUID("Owner", channel.owner);
            entry.putString("Mode", channel.mode.serializedName());
            ListTag whitelist = new ListTag();
            for (UUID member : channel.whitelist) {
                whitelist.add(new IntArrayTag(UUIDUtil.uuidToIntArray(member)));
            }
            entry.put("Whitelist", whitelist);
            if (channel.boundArray != null) {
                entry.putUUID("BoundArray", channel.boundArray);
            }
            ListTag slots = new ListTag();
            for (int s = 0; s < ChannelLedger.SLOTS; s++) {
                DriveLedger mounted = channel.ledger.driveAt(s);
                if (mounted != null) {
                    CompoundTag slotTag = new CompoundTag();
                    slotTag.putInt("Slot", s);
                    slotTag.putUUID("Id", mounted.id());
                    slots.add(slotTag);
                }
            }
            entry.put("DriveSlots", slots);
            entry.putLong("ContentRevision", channel.ledger.revision());
            entry.putLong("MetaRevision", channel.metaRevision);
            channelsList.add(entry);
        }
        tag.put("Channels", channelsList);

        ListTag mounts = new ListTag();
        for (Map.Entry<UUID, UUID> e : this.driveMounts.entrySet()) {
            CompoundTag mount = new CompoundTag();
            mount.putUUID("Drive", e.getKey());
            mount.putUUID("Array", e.getValue());
            mounts.add(mount);
        }
        tag.put("DriveMounts", mounts);

        ListTag names = new ListTag();
        for (Map.Entry<UUID, String> e : this.knownNames.entrySet()) {
            CompoundTag name = new CompoundTag();
            name.putUUID("Id", e.getKey());
            name.putString("Name", e.getValue());
            names.add(name);
        }
        tag.put("KnownNames", names);
        return tag;
    }

    public static SuperbiaStorageData load(CompoundTag tag, HolderLookup.Provider registries) {
        SuperbiaStorageData data = new SuperbiaStorageData();
        boolean repaired = false;

        int version = tag.getInt("SchemaVersion");
        if (version > SCHEMA_VERSION) {
            LOGGER.warn("[superbia/storage] world data schema {} is newer than supported {}; loading best-effort",
                    version, SCHEMA_VERSION);
        }

        data.types = TypeTable.load(tag.getList("Types", Tag.TAG_COMPOUND), registries);

        ListTag drivesList = tag.getList("Drives", Tag.TAG_COMPOUND);
        for (int i = 0; i < drivesList.size(); i++) {
            CompoundTag entry = drivesList.getCompound(i);
            if (!entry.hasUUID("Id")) {
                LOGGER.warn("[superbia/storage] skipping drive entry {} without a valid id", i);
                repaired = true;
                continue;
            }
            UUID driveId = entry.getUUID("Id");
            DriveLedger ledger;
            try {
                ledger = LedgerCodec.decode(driveId, entry.getByteArray("Data"));
            } catch (LedgerCodecException e) {
                LOGGER.warn("[superbia/storage] failed to decode drive {}: {}; treating it as empty",
                        driveId, e.getMessage());
                ledger = new DriveLedger(driveId);
                repaired = true;
            }
            data.drives.put(driveId, ledger);
        }

        ListTag channelsList = tag.getList("Channels", Tag.TAG_COMPOUND);
        Map<UUID, Long> storedRevisions = new HashMap<>();
        for (int i = 0; i < channelsList.size(); i++) {
            CompoundTag entry = channelsList.getCompound(i);
            if (!entry.hasUUID("Id") || !entry.hasUUID("Owner")) {
                LOGGER.warn("[superbia/storage] skipping channel entry {} without valid id/owner", i);
                repaired = true;
                continue;
            }
            UUID channelId = entry.getUUID("Id");
            String name = entry.getString("Name");
            UUID owner = entry.getUUID("Owner");
            ChannelLedger ledger = new ChannelLedger(0L);
            ListTag slots = entry.getList("DriveSlots", Tag.TAG_COMPOUND);
            long storedRevision = entry.getLong("ContentRevision");
            storedRevisions.put(channelId, storedRevision);
            for (int j = 0; j < slots.size(); j++) {
                CompoundTag slotTag = slots.getCompound(j);
                int slot = slotTag.getInt("Slot");
                if (slot < 0 || slot >= ChannelLedger.SLOTS || !slotTag.hasUUID("Id")) {
                    LOGGER.warn("[superbia/storage] channel {} has an invalid drive slot entry; dropping it", channelId);
                    repaired = true;
                    continue;
                }
                UUID driveId = slotTag.getUUID("Id");
                DriveLedger drive = data.drives.get(driveId);
                if (drive == null) {
                    drive = new DriveLedger(driveId);
                    data.drives.put(driveId, drive);
                    LOGGER.warn("[superbia/storage] channel {} references unknown drive {}; created an empty ledger",
                            channelId, driveId);
                    repaired = true;
                }
                boolean duplicate = false;
                for (int s = 0; s < ChannelLedger.SLOTS; s++) {
                    DriveLedger mounted = ledger.driveAt(s);
                    if (mounted != null && mounted.id().equals(driveId)) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate || !ledger.mount(slot, drive)) {
                    LOGGER.warn("[superbia/storage] channel {} could not mount drive {} in slot {} (duplicate or overflow); dropped",
                            channelId, driveId, slot);
                    repaired = true;
                }
            }
            ChannelRecord channel = new ChannelRecord(channelId, name, owner, ledger);
            channel.mode = AccessMode.fromName(entry.getString("Mode"));
            ListTag whitelist = entry.getList("Whitelist", Tag.TAG_INT_ARRAY);
            for (int j = 0; j < whitelist.size(); j++) {
                Tag member = whitelist.get(j);
                if (member instanceof IntArrayTag array && array.getAsIntArray().length == 4) {
                    channel.whitelist.add(UUIDUtil.uuidFromIntArray(array.getAsIntArray()));
                }
            }
            channel.boundArray = entry.hasUUID("BoundArray") ? entry.getUUID("BoundArray") : null;
            channel.metaRevision = entry.getLong("MetaRevision");
            data.channels.put(channelId, channel);
        }

        // A drive may only be mounted in one channel; the first channel wins.
        Map<UUID, UUID> driveOwner = new HashMap<>();
        for (ChannelRecord channel : data.channels.values()) {
            for (int s = 0; s < ChannelLedger.SLOTS; s++) {
                DriveLedger mounted = channel.ledger.driveAt(s);
                if (mounted == null) {
                    continue;
                }
                UUID previous = driveOwner.get(mounted.id());
                if (previous == null) {
                    driveOwner.put(mounted.id(), channel.id);
                } else if (!previous.equals(channel.id)) {
                    LOGGER.warn("[superbia/storage] drive {} appears in channels {} and {}; removing it from {}",
                            mounted.id(), previous, channel.id, channel.id);
                    channel.ledger.unmount(s);
                    repaired = true;
                }
            }
        }
        for (ChannelRecord channel : data.channels.values()) {
            Long stored = storedRevisions.get(channel.id);
            if (stored != null) {
                channel.ledger.restoreRevision(stored);
            }
        }

        ListTag mounts = tag.getList("DriveMounts", Tag.TAG_COMPOUND);
        for (int i = 0; i < mounts.size(); i++) {
            CompoundTag mount = mounts.getCompound(i);
            if (!mount.hasUUID("Drive") || !mount.hasUUID("Array")) {
                repaired = true;
                continue;
            }
            UUID driveId = mount.getUUID("Drive");
            UUID arrayId = mount.getUUID("Array");
            if (!data.drives.containsKey(driveId)) {
                data.drives.put(driveId, new DriveLedger(driveId));
                LOGGER.warn("[superbia/storage] drive mount references unknown drive {}; created an empty ledger", driveId);
                repaired = true;
            }
            UUID previous = data.driveMounts.get(driveId);
            if (previous == null) {
                data.driveMounts.put(driveId, arrayId);
            } else if (!previous.equals(arrayId)) {
                LOGGER.warn("[superbia/storage] drive {} is claimed by arrays {} and {}; keeping the first",
                        driveId, previous, arrayId);
                repaired = true;
            }
        }

        // Channel bindings are authoritative for mounted drives.
        for (ChannelRecord channel : data.channels.values()) {
            if (channel.boundArray == null) {
                continue;
            }
            for (int s = 0; s < ChannelLedger.SLOTS; s++) {
                DriveLedger mounted = channel.ledger.driveAt(s);
                if (mounted == null) {
                    continue;
                }
                UUID previous = data.driveMounts.put(mounted.id(), channel.boundArray);
                if (previous != null && !previous.equals(channel.boundArray)) {
                    LOGGER.warn("[superbia/storage] drive {} mount claim {} conflicts with channel {} bound to {}; using the channel binding",
                            mounted.id(), previous, channel.id, channel.boundArray);
                    repaired = true;
                }
            }
        }

        ListTag names = tag.getList("KnownNames", Tag.TAG_COMPOUND);
        for (int i = 0; i < names.size(); i++) {
            CompoundTag name = names.getCompound(i);
            if (name.hasUUID("Id")) {
                data.knownNames.put(name.getUUID("Id"), name.getString("Name"));
            }
        }

        if (repaired) {
            data.setDirty();
        }
        return data;
    }
}
