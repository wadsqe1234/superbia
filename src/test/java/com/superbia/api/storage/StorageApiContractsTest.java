package com.superbia.api.storage;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Target-side contract checks for the public storage snapshots used by external integrations. */
class StorageApiContractsTest {
    @Test
    void channelInfoPreservesStableValueSemantics() {
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000002");
        StorageChannelInfo info = new StorageChannelInfo(id, "Main", owner, true, 3, 12_000, 14, 98_765_432_100L);
        assertEquals(id, info.id());
        assertEquals("Main", info.name());
        assertEquals(owner, info.ownerId());
        assertEquals(true, info.publicAccess());
        assertEquals(3, info.installedDrives());
        assertEquals(12_000, info.typeCapacity());
        assertEquals(14, info.typeCount());
        assertEquals(98_765_432_100L, info.totalCount());
        assertEquals(info, new StorageChannelInfo(id, "Main", owner, true, 3, 12_000, 14, 98_765_432_100L));
    }

    @Test
    void interfaceBindingRequiresChannelAndAuthorisingActorButAllowsZeroRevision() {
        UUID channel = UUID.fromString("00000000-0000-0000-0000-000000000010");
        UUID actor = UUID.fromString("00000000-0000-0000-0000-000000000020");
        StorageInterfaceBinding binding = new StorageInterfaceBinding(channel, actor, 0L);
        assertEquals(channel, binding.channelId());
        assertEquals(actor, binding.actorId());
        assertEquals(0L, binding.revision());
        assertEquals(binding, new StorageInterfaceBinding(channel, actor, 0L));
        assertThrows(NullPointerException.class, () -> new StorageInterfaceBinding(null, actor, 1L));
        assertThrows(NullPointerException.class, () -> new StorageInterfaceBinding(channel, null, 1L));
    }

    @Test
    void storedTypeClampsInvalidCountAndNormalisesNullDescriptor() {
        StorageStoredType type = new StorageStoredType(null, -42L);
        assertEquals(0L, type.count());
        assertEquals(123L, new StorageStoredType(null, 123L).count());
    }

    @Test
    void storageFacadeKeepsUpstreamVersionAndPublicMethodSignatures() throws ReflectiveOperationException {
        assertEquals(1, StorageApi.API_VERSION);
        assertEquals(1024, StorageApi.MAX_CONTENT_PAGE);
        Method channel = StorageApi.class.getMethod("channel", net.minecraft.server.MinecraftServer.class, UUID.class);
        assertEquals(java.util.Optional.class, channel.getReturnType());
        assertNotNull(StorageApi.class.getMethod("accessibleChannels",
                net.minecraft.server.MinecraftServer.class, UUID.class));
        assertNotNull(StorageApi.class.getMethod("canAccess",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class));
        assertNotNull(StorageApi.class.getMethod("contents",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class, int.class, int.class));
        assertNotNull(StorageApi.class.getMethod("count",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class,
                net.minecraft.world.item.ItemStack.class));
        assertNotNull(StorageApi.class.getMethod("interfaceBinding",
                net.minecraft.server.level.ServerLevel.class, net.minecraft.core.BlockPos.class));
        assertNotNull(StorageApi.class.getMethod("insert",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class,
                net.minecraft.world.item.ItemStack.class, long.class, boolean.class));
        assertNotNull(StorageApi.class.getMethod("extract",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class,
                net.minecraft.world.item.ItemStack.class, long.class, boolean.class));
    }
}
