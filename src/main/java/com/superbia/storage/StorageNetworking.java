package com.superbia.storage;

import com.superbia.Superbia;
import com.superbia.storage.net.BayBindChannelPayload;
import com.superbia.storage.net.BayCreateChannelPayload;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.BayUnbindChannelPayload;
import com.superbia.storage.net.InterfaceBindChannelPayload;
import com.superbia.storage.net.InterfaceFilterAddPayload;
import com.superbia.storage.net.InterfaceFilterAddNamePayload;
import com.superbia.storage.net.InterfaceFilterRemovePayload;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.InterfaceSetFilterModePayload;
import com.superbia.storage.net.InterfaceSetAutoPickupPayload;
import com.superbia.storage.net.InterfaceSetModePayload;
import com.superbia.storage.net.InterfaceSetPickupRadiusPayload;
import com.superbia.storage.net.InterfaceUnbindPayload;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelListRequestPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeleteChannelPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageDepositPayload;
import com.superbia.storage.net.StorageExtractPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageKeyOpenPayload;
import com.superbia.storage.net.StorageManageInfoRequestPayload;
import com.superbia.storage.net.StorageOpenRequestPayload;
import com.superbia.storage.net.StorageQuickDepositPayload;
import com.superbia.storage.net.StorageQuickWithdrawPayload;
import com.superbia.storage.net.StorageReaderStatePayload;
import com.superbia.storage.net.StorageReaderUnbindPayload;
import com.superbia.storage.net.StorageRenameChannelPayload;
import com.superbia.storage.net.StorageSetAccessModePayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageSubscribePayload;
import com.superbia.storage.net.StorageUnsubscribePayload;
import com.superbia.storage.net.StorageWhitelistAddPayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.StorageWhitelistRemovePayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all storage payloads under protocol version "1": 28 client-to-server and 12
 * server-to-client payloads, each with a unique {@code superbia:} id and its own codec/handler pair.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StorageNetworking {
    private StorageNetworking() {}

    public static final String PROTOCOL_VERSION = "1";

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // ── C2S ──────────────────────────────────────────────────────────────
        registrar.playToServer(StorageOpenRequestPayload.TYPE, StorageOpenRequestPayload.CODEC,
                StorageOpenRequestPayload::handle);
        registrar.playToServer(StorageChannelListRequestPayload.TYPE, StorageChannelListRequestPayload.CODEC,
                StorageChannelListRequestPayload::handle);
        registrar.playToServer(StorageSubscribePayload.TYPE, StorageSubscribePayload.CODEC,
                StorageSubscribePayload::handle);
        registrar.playToServer(StorageUnsubscribePayload.TYPE, StorageUnsubscribePayload.CODEC,
                StorageUnsubscribePayload::handle);
        registrar.playToServer(StorageDepositPayload.TYPE, StorageDepositPayload.CODEC,
                StorageDepositPayload::handle);
        registrar.playToServer(StorageExtractPayload.TYPE, StorageExtractPayload.CODEC,
                StorageExtractPayload::handle);
        registrar.playToServer(StorageQuickWithdrawPayload.TYPE, StorageQuickWithdrawPayload.CODEC,
                StorageQuickWithdrawPayload::handle);
        registrar.playToServer(StorageQuickDepositPayload.TYPE, StorageQuickDepositPayload.CODEC,
                StorageQuickDepositPayload::handle);
        registrar.playToServer(StorageManageInfoRequestPayload.TYPE, StorageManageInfoRequestPayload.CODEC,
                StorageManageInfoRequestPayload::handle);
        registrar.playToServer(StorageRenameChannelPayload.TYPE, StorageRenameChannelPayload.CODEC,
                StorageRenameChannelPayload::handle);
        registrar.playToServer(StorageSetAccessModePayload.TYPE, StorageSetAccessModePayload.CODEC,
                StorageSetAccessModePayload::handle);
        registrar.playToServer(StorageWhitelistAddPayload.TYPE, StorageWhitelistAddPayload.CODEC,
                StorageWhitelistAddPayload::handle);
        registrar.playToServer(StorageWhitelistRemovePayload.TYPE, StorageWhitelistRemovePayload.CODEC,
                StorageWhitelistRemovePayload::handle);
        registrar.playToServer(StorageDeleteChannelPayload.TYPE, StorageDeleteChannelPayload.CODEC,
                StorageDeleteChannelPayload::handle);
        registrar.playToServer(BayCreateChannelPayload.TYPE, BayCreateChannelPayload.CODEC,
                BayCreateChannelPayload::handle);
        registrar.playToServer(BayBindChannelPayload.TYPE, BayBindChannelPayload.CODEC,
                BayBindChannelPayload::handle);
        registrar.playToServer(BayUnbindChannelPayload.TYPE, BayUnbindChannelPayload.CODEC,
                BayUnbindChannelPayload::handle);
        registrar.playToServer(StorageReaderUnbindPayload.TYPE, StorageReaderUnbindPayload.CODEC,
                StorageReaderUnbindPayload::handle);
        registrar.playToServer(StorageKeyOpenPayload.TYPE, StorageKeyOpenPayload.CODEC,
                StorageKeyOpenPayload::handle);
        registrar.playToServer(InterfaceBindChannelPayload.TYPE, InterfaceBindChannelPayload.CODEC,
                InterfaceBindChannelPayload::handle);
        registrar.playToServer(InterfaceUnbindPayload.TYPE, InterfaceUnbindPayload.CODEC,
                InterfaceUnbindPayload::handle);
        registrar.playToServer(InterfaceSetModePayload.TYPE, InterfaceSetModePayload.CODEC,
                InterfaceSetModePayload::handle);
        registrar.playToServer(InterfaceSetAutoPickupPayload.TYPE, InterfaceSetAutoPickupPayload.CODEC,
                InterfaceSetAutoPickupPayload::handle);
        registrar.playToServer(InterfaceSetPickupRadiusPayload.TYPE, InterfaceSetPickupRadiusPayload.CODEC,
                InterfaceSetPickupRadiusPayload::handle);
        registrar.playToServer(InterfaceSetFilterModePayload.TYPE, InterfaceSetFilterModePayload.CODEC,
                InterfaceSetFilterModePayload::handle);
        registrar.playToServer(InterfaceFilterAddPayload.TYPE, InterfaceFilterAddPayload.CODEC,
                InterfaceFilterAddPayload::handle);
        registrar.playToServer(InterfaceFilterAddNamePayload.TYPE, InterfaceFilterAddNamePayload.CODEC,
                InterfaceFilterAddNamePayload::handle);
        registrar.playToServer(InterfaceFilterRemovePayload.TYPE, InterfaceFilterRemovePayload.CODEC,
                InterfaceFilterRemovePayload::handle);

        // ── S2C ──────────────────────────────────────────────────────────────
        registrar.playToClient(StorageChannelListPayload.TYPE, StorageChannelListPayload.CODEC,
                StorageChannelListPayload::handle);
        registrar.playToClient(StorageHeaderPayload.TYPE, StorageHeaderPayload.CODEC,
                StorageHeaderPayload::handle);
        registrar.playToClient(StorageSnapshotChunkPayload.TYPE, StorageSnapshotChunkPayload.CODEC,
                StorageSnapshotChunkPayload::handle);
        registrar.playToClient(StorageSnapshotCompletePayload.TYPE, StorageSnapshotCompletePayload.CODEC,
                StorageSnapshotCompletePayload::handle);
        registrar.playToClient(StorageDeltaPayload.TYPE, StorageDeltaPayload.CODEC,
                StorageDeltaPayload::handle);
        registrar.playToClient(StorageChannelMetaPayload.TYPE, StorageChannelMetaPayload.CODEC,
                StorageChannelMetaPayload::handle);
        registrar.playToClient(StorageClosedPayload.TYPE, StorageClosedPayload.CODEC,
                StorageClosedPayload::handle);
        registrar.playToClient(StorageFeedbackPayload.TYPE, StorageFeedbackPayload.CODEC,
                StorageFeedbackPayload::handle);
        registrar.playToClient(StorageWhitelistPayload.TYPE, StorageWhitelistPayload.CODEC,
                StorageWhitelistPayload::handle);
        registrar.playToClient(BayInfoPayload.TYPE, BayInfoPayload.CODEC,
                BayInfoPayload::handle);
        registrar.playToClient(StorageReaderStatePayload.TYPE, StorageReaderStatePayload.CODEC,
                StorageReaderStatePayload::handle);
        registrar.playToClient(InterfaceInfoPayload.TYPE, InterfaceInfoPayload.CODEC,
                InterfaceInfoPayload::handle);
    }
}
