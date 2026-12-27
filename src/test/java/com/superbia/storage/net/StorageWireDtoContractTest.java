package com.superbia.storage.net;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Static contract for staged storage wire DTOs; handlers/networking are intentionally not part of this stage. */
class StorageWireDtoContractTest {
    private static final List<String> STAGED = List.of(
            "BayBindChannelPayload", "BayCreateChannelPayload", "BayInfoPayload", "BayUnbindChannelPayload",
            "InterfaceBindChannelPayload", "InterfaceFilterAddNamePayload", "InterfaceFilterAddPayload",
            "InterfaceFilterRemovePayload", "InterfaceInfoPayload", "InterfaceSetAutoPickupPayload",
            "InterfaceSetFilterModePayload", "InterfaceSetModePayload", "InterfaceSetPickupRadiusPayload",
            "InterfaceUnbindPayload", "StorageChannelListPayload", "StorageChannelListRequestPayload",
            "StorageChannelMetaPayload", "StorageClosedPayload", "StorageDeleteChannelPayload",
            "StorageDeltaPayload", "StorageDepositPayload", "StorageExtractPayload", "StorageFeedbackPayload",
            "StorageHeaderPayload", "StorageKeyOpenPayload", "StorageManageInfoRequestPayload",
            "StorageOpenRequestPayload", "StorageQuickDepositPayload", "StorageQuickWithdrawPayload",
            "StorageReaderStatePayload", "StorageReaderUnbindPayload", "StorageRenameChannelPayload",
            "StorageSetAccessModePayload", "StorageSnapshotChunkPayload", "StorageSnapshotCompletePayload",
            "StorageSubscribePayload", "StorageUnsubscribePayload", "StorageWhitelistAddPayload",
            "StorageWhitelistPayload", "StorageWhitelistRemovePayload");

    @Test
    void allStagedRecordsHaveUniqueTargetPayloadIdsAndCodecsButNoHandlers() throws Exception {
        assertEquals(40, STAGED.size());
        Set<String> ids = new HashSet<>();
        for (String name : STAGED) {
            Class<?> type = Class.forName("com.superbia.storage.net." + name);
            assertTrue(type.isRecord(), name);
            assertTrue(CustomPacketPayload.class.isAssignableFrom(type), name);
            assertNotNull(type.getMethod("type").getReturnType(), name);
            Object payloadType = type.getField("TYPE").get(null);
            assertInstanceOf(CustomPacketPayload.Type.class, payloadType, name);
            var id = ((CustomPacketPayload.Type<?>) payloadType).id();
            assertEquals("superbia", id.getNamespace(), name);
            assertTrue(ids.add(id.getPath()), "duplicate payload id " + id);
            assertNotNull(type.getField("CODEC").get(null), name);
            for (Method method : type.getDeclaredMethods()) assertNotEquals("handle", method.getName(), name);
        }
        assertEquals(40, ids.size());
    }
}
