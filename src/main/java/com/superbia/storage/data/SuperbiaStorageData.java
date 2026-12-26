package com.superbia.storage.data;

import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.ChannelLedger;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.LedgerCodec;
import com.superbia.storage.core.LedgerCodecException;
import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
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
 * {@link #save()} builds the tag synchronously without side effects. Target
 * {@link SavedDataType#codecFactory()} owns persistence; the codec delegates to the same
 * validated schema loader/saver.</p>
 */
public class SuperbiaStorageData extends SavedData {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-storage");

    public static final int SCHEMA_VERSION = 1;
    public static final String FILE_NAME = "superbia_storage";

    public static final Codec<SuperbiaStorageData> CODEC =
            CompoundTag.CODEC.xmap(SuperbiaStorageData::load, SuperbiaStorageData::save);

    public static final SavedDataType<SuperbiaStorageData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("superbia", FILE_NAME), SuperbiaStorageData::new, CODEC);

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

    private static void putUuid(CompoundTag tag, String key, UUID value) {
        tag.putIntArray(key, UUIDUtil.uuidToIntArray(value));
    }

    private static UUID getUuid(CompoundTag tag, String key) {
        int[] raw = tag.getIntArray(key).orElse(null);
        return raw != null && raw.length == 4 ? UUIDUtil.uuidFromIntArray(raw) : null;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SchemaVersion", SCHEMA_VERSION);
        tag.put("Types", this.types.save());

        ListTag drivesList = new ListTag();
        for (DriveLedger ledger : this.drives.values()) {
            CompoundTag entry = new CompoundTag();
            putUuid(entry, "Id", ledger.id());
            entry.putByteArray("Data", LedgerCodec.encode(ledger));
            entry.putInt("TypeCount", ledger.typeCount());
            entry.putLong("TotalCount", ledger.totalCount());
            drivesList.add(entry);
        }
        tag.put("Drives", drivesList);

        ListTag channelsList = new ListTag();
        for (ChannelRecord channel : this.channels.values()) {
            CompoundTag entry = new CompoundTag();
            putUuid(entry, "Id", channel.id);
            entry.putString("Name", channel.name);
            putUuid(entry, "Owner", channel.owner);
            entry.putString("Mode", channel.mode.serializedName());
            ListTag whitelist = new ListTag();
            for (UUID member : channel.whitelist) {
                whitelist.add(new IntArrayTag(UUIDUtil.uuidToIntArray(member)));
            }
            entry.put("Whitelist", whitelist);
            if (channel.boundArray != null) {
                putUuid(entry, "BoundArray", channel.boundArray);
            }
            ListTag slots = new ListTag();
            for (int s = 0; s < ChannelLedger.SLOTS; s++) {
                DriveLedger mounted = channel.ledger.driveAt(s);
                if (mounted != null) {
                    CompoundTag slotTag = new CompoundTag();
                    slotTag.putInt("Slot", s);
                    putUuid(slotTag, "Id", mounted.id());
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
            putUuid(mount, "Drive", e.getKey());
            putUuid(mount, "Array", e.getValue());
            mounts.add(mount);
        }
        tag.put("DriveMounts", mounts);

        ListTag names = new ListTag();
        for (Map.Entry<UUID, String> e : this.knownNames.entrySet()) {
            CompoundTag name = new CompoundTag();
            putUuid(name, "Id", e.getKey());
            name.putString("Name", e.getValue());
            names.add(name);
        }
        tag.put("KnownNames", names);
        return tag;
    }

    public static SuperbiaStorageData load(CompoundTag tag) {
        SuperbiaStorageData data = new SuperbiaStorageData();
        boolean repaired = false;

        int version = tag.getIntOr("SchemaVersion", 0);
        if (version > SCHEMA_VERSION) {
            LOGGER.warn("[superbia/storage] world data schema {} is newer than supported {}; loading best-effort",
                    version, SCHEMA_VERSION);
        }

        data.types = TypeTable.load(tag.getListOrEmpty("Types"));

        ListTag drivesList = tag.getListOrEmpty("Drives");
        for (int i = 0; i < drivesList.size(); i++) {
            CompoundTag entry = drivesList.getCompoundOrEmpty(i);
            UUID driveId = getUuid(entry, "Id");
            if (driveId == null) {
                LOGGER.warn("[superbia/storage] skipping drive entry {} without a valid id", i);
                repaired = true;
                continue;
            }
            DriveLedger ledger;
            try {
                ledger = LedgerCodec.decode(driveId, entry.getByteArray("Data").orElse(new byte[0]));
            } catch (LedgerCodecException e) {
                LOGGER.warn("[superbia/storage] failed to decode drive {}: {}; treating it as empty",
                        driveId, e.getMessage());
                ledger = new DriveLedger(driveId);
                repaired = true;
            }
            data.drives.put(driveId, ledger);
        }

        ListTag channelsList = tag.getListOrEmpty("Channels");
        Map<UUID, Long> storedRevisions = new HashMap<>();
        for (int i = 0; i < channelsList.size(); i++) {
            CompoundTag entry = channelsList.getCompoundOrEmpty(i);
            UUID channelId = getUuid(entry, "Id");
            UUID owner = getUuid(entry, "Owner");
            if (channelId == null || owner == null) {
                LOGGER.warn("[superbia/storage] skipping channel entry {} without valid id/owner", i);
                repaired = true;
                continue;
            }
            String name = entry.getStringOr("Name", "");
            ChannelLedger ledger = new ChannelLedger(0L);
            ListTag slots = entry.getListOrEmpty("DriveSlots");
            long storedRevision = entry.getLongOr("ContentRevision", 0L);
            storedRevisions.put(channelId, storedRevision);
            for (int j = 0; j < slots.size(); j++) {
                CompoundTag slotTag = slots.getCompoundOrEmpty(j);
                int slot = slotTag.getIntOr("Slot", 0);
                UUID driveId = getUuid(slotTag, "Id");
                if (slot < 0 || slot >= ChannelLedger.SLOTS || driveId == null) {
                    LOGGER.warn("[superbia/storage] channel {} has an invalid drive slot entry; dropping it", channelId);
                    repaired = true;
                    continue;
                }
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
            channel.mode = AccessMode.fromName(entry.getStringOr("Mode", ""));
            ListTag whitelist = entry.getListOrEmpty("Whitelist");
            for (int j = 0; j < whitelist.size(); j++) {
                Tag member = whitelist.get(j);
                if (member instanceof IntArrayTag array && array.getAsIntArray().length == 4) {
                    channel.whitelist.add(UUIDUtil.uuidFromIntArray(array.getAsIntArray()));
                }
            }
            channel.boundArray = getUuid(entry, "BoundArray");
            channel.metaRevision = entry.getLongOr("MetaRevision", 0L);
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

        ListTag mounts = tag.getListOrEmpty("DriveMounts");
        for (int i = 0; i < mounts.size(); i++) {
            CompoundTag mount = mounts.getCompoundOrEmpty(i);
            UUID driveId = getUuid(mount, "Drive");
            UUID arrayId = getUuid(mount, "Array");
            if (driveId == null || arrayId == null) {
                repaired = true;
                continue;
            }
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

        ListTag names = tag.getListOrEmpty("KnownNames");
        for (int i = 0; i < names.size(); i++) {
            CompoundTag name = names.getCompoundOrEmpty(i);
            UUID playerId = getUuid(name, "Id");
            if (playerId != null) {
                data.knownNames.put(playerId, name.getStringOr("Name", ""));
            }
        }

        if (repaired) {
            data.setDirty();
        }
        return data;
    }
}
