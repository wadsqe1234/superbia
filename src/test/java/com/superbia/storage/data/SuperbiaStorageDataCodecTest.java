package com.superbia.storage.data;

import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuperbiaStorageDataCodecTest {
    @Test
    void storageMetadataDrivesAndChannelsRoundTripThroughTargetCodec() {
        SuperbiaStorageData original = new SuperbiaStorageData();
        UUID driveId = UUID.fromString("11111111-2222-3333-4444-555555555555");
        UUID channelId = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        UUID owner = UUID.fromString("12345678-1234-5678-9abc-def012345678");
        UUID member = UUID.fromString("87654321-4321-8765-cba9-876543210fed");
        UUID array = UUID.fromString("99999999-8888-7777-6666-555555555555");

        DriveLedger drive = original.getOrCreateDrive(driveId, new boolean[1]);
        assertEquals(42L, drive.add(7, 42L));
        ChannelRecord channel = original.createChannel(channelId, "base", owner);
        channel.mode = AccessMode.PUBLIC;
        channel.whitelist.add(member);
        channel.boundArray = array;
        channel.metaRevision = 9L;
        assertTrue(channel.ledger.mount(3, drive));
        original.driveMounts.put(driveId, array);
        original.knownNames.put(owner, "Dev");

        Tag encoded = SuperbiaStorageData.CODEC.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
        SuperbiaStorageData decoded = SuperbiaStorageData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

        DriveLedger decodedDrive = decoded.findDrive(driveId);
        ChannelRecord decodedChannel = decoded.findChannel(channelId);
        assertNotNull(decodedDrive);
        assertNotNull(decodedChannel);
        assertEquals(42L, decodedDrive.get(7));
        assertEquals(42L, decodedDrive.totalCount());
        assertEquals(1L, decodedDrive.revision());
        assertEquals("base", decodedChannel.name);
        assertEquals(owner, decodedChannel.owner);
        assertEquals(AccessMode.PUBLIC, decodedChannel.mode);
        assertTrue(decodedChannel.whitelist.contains(member));
        assertEquals(array, decodedChannel.boundArray);
        assertEquals(9L, decodedChannel.metaRevision);
        DriveLedger mounted = decodedChannel.ledger.driveAt(3);
        assertNotNull(mounted);
        assertEquals(driveId, mounted.id());
        assertEquals(channel.ledger.revision(), decodedChannel.ledger.revision());
        assertEquals(array, decoded.driveMounts.get(driveId));
        assertEquals("Dev", decoded.knownNames.get(owner));
        assertEquals(0, decoded.types.size());
        assertFalse(decoded.isDirty());
    }
}
