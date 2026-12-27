package com.superbia.client.storage;

import com.superbia.client.DriveArrayScreen;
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
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.UUID;

/**
 * Client-side bridge between storage payload handlers, the shared {@link StorageClientState} and the
 * open screens. Only loaded on the physical client (payload handlers run after enqueueWork there).
 *
 * <p>Target-26 adaptation: server-bound payloads go through
 * {@link ClientPacketDistributor#sendToServer} (the legacy {@code PacketDistributor} entry is no
 * longer the client-side sender). Bay info still goes straight to {@link DriveArrayScreen}; interface
 * info goes through {@link StorageInterfaceScreenHook} because the black-hole interface screen and
 * its server side are not migrated yet. No payload handler or screen factory is registered here.</p>
 */
public final class StorageClient {
    private StorageClient() {}

    private static final StorageClientState STATE = new StorageClientState();
    private static int nextRequestId = 0;

    public static StorageClientState state() {
        return STATE;
    }

    // ------------------------------------------------------------------ incoming S2C

    public static void onChannelList(StorageChannelListPayload payload) {
        STATE.onChannelList(payload);
    }

    public static void onHeader(StorageHeaderPayload payload) {
        STATE.resetForHeader(payload);
    }

    public static void onChunk(StorageSnapshotChunkPayload payload) {
        if (STATE.onChunk(payload)) {
            resubscribeCurrent();
        }
    }

    public static void onComplete(StorageSnapshotCompletePayload payload) {
        if (STATE.onComplete(payload)) {
            resubscribeCurrent();
        }
    }

    public static void onDelta(StorageDeltaPayload payload) {
        if (STATE.onDelta(payload)) {
            resubscribeCurrent();
        }
    }

    public static void onMeta(StorageChannelMetaPayload payload) {
        STATE.onMeta(payload);
    }

    public static void onClosed(StorageClosedPayload payload) {
        if (STATE.onClosed(payload)) {
            requestChannelList();
        }
    }

    public static void onFeedback(StorageFeedbackPayload payload) {
        STATE.applyFeedback(payload.code());
    }

    public static void onWhitelist(StorageWhitelistPayload payload) {
        STATE.onWhitelist(payload);
    }

    public static void onBayInfo(BayInfoPayload payload) {
        DriveArrayScreen.onBayInfo(payload);
    }

    public static void onInterfaceInfo(InterfaceInfoPayload payload) {
        // The black-hole interface block, its server side and its screen are not migrated or
        // registered on this line yet; the hook is a no-op until that screen installs a sink.
        StorageInterfaceScreenHook.onInfo(payload);
    }

    /** Reader mode switch: a bound channel enables bound mode; a null channel returns to channel choice. */
    public static void onReaderState(StorageReaderStatePayload payload) {
        if (payload.channelId() != null) {
            STATE.boundMode = true;
            STATE.boundChannelId = payload.channelId();
            STATE.boundChannelName = payload.channelName();
            if (STATE.currentChannelId == null || !STATE.currentChannelId.equals(payload.channelId())) {
                // The state packet may arrive before the subscription header; stay in a waiting
                // state so the terminal never renders a channel-list frame for a bound reader.
                STATE.resetForChannelList();
                STATE.phase = StorageClientState.SyncPhase.WAITING_HEADER;
            }
            return;
        }
        STATE.boundMode = false;
        STATE.boundChannelId = null;
        STATE.boundChannelName = null;
        STATE.resetForChannelList();
        requestChannelList();
    }

    private static void resubscribeCurrent() {
        UUID channelId = STATE.currentChannelId;
        if (channelId != null) {
            ClientPacketDistributor.sendToServer(new StorageSubscribePayload(channelId));
        }
    }

    // ------------------------------------------------------------------ outgoing C2S helpers

    public static void openStorageTerminalRequest() {
        ClientPacketDistributor.sendToServer(StorageOpenRequestPayload.INSTANCE);
    }

    public static void requestChannelList() {
        STATE.lastRequestId = ++nextRequestId;
        ClientPacketDistributor.sendToServer(new StorageChannelListRequestPayload(nextRequestId));
    }

    public static void subscribe(UUID channelId) {
        STATE.phase = StorageClientState.SyncPhase.WAITING_HEADER;
        ClientPacketDistributor.sendToServer(new StorageSubscribePayload(channelId));
    }

    public static void unsubscribe(UUID channelId) {
        ClientPacketDistributor.sendToServer(new StorageUnsubscribePayload(channelId));
    }

    /** Asks the server to remove the current binding of the reader that owns this terminal menu. */
    public static void unbindReader() {
        ClientPacketDistributor.sendToServer(StorageReaderUnbindPayload.INSTANCE);
    }

    /** Hotkey path: asks the server to use the portable reader found in the player's inventory. */
    public static void openPortableReaderFromInventory() {
        ClientPacketDistributor.sendToServer(StorageKeyOpenPayload.INSTANCE);
    }

    public static void deposit(UUID channelId, boolean single) {
        ClientPacketDistributor.sendToServer(new StorageDepositPayload(channelId, single));
    }

    public static void extract(UUID channelId, int typeId, int amount) {
        ClientPacketDistributor.sendToServer(new StorageExtractPayload(channelId, typeId, amount));
    }

    public static void quickWithdraw(UUID channelId, int typeId) {
        ClientPacketDistributor.sendToServer(new StorageQuickWithdrawPayload(channelId, typeId));
    }

    public static void quickDeposit(UUID channelId, int inventorySlot) {
        ClientPacketDistributor.sendToServer(new StorageQuickDepositPayload(channelId, inventorySlot));
    }

    public static void requestManageInfo(UUID channelId) {
        ClientPacketDistributor.sendToServer(new StorageManageInfoRequestPayload(channelId));
    }

    /** Asks the server to replace the terminal menu with the crafting menu bound to {@code channelId}. */
    public static void renameChannel(UUID channelId, String name) {
        ClientPacketDistributor.sendToServer(new StorageRenameChannelPayload(channelId, name));
    }

    public static void setAccessMode(UUID channelId, boolean publicAccess) {
        ClientPacketDistributor.sendToServer(new StorageSetAccessModePayload(channelId, publicAccess));
    }

    public static void whitelistAdd(UUID channelId, String playerName) {
        ClientPacketDistributor.sendToServer(new StorageWhitelistAddPayload(channelId, playerName));
    }

    public static void whitelistRemove(UUID channelId, UUID targetUuid) {
        ClientPacketDistributor.sendToServer(new StorageWhitelistRemovePayload(channelId, targetUuid));
    }

    public static void deleteChannel(UUID channelId) {
        ClientPacketDistributor.sendToServer(new StorageDeleteChannelPayload(channelId));
    }

    public static void bayCreateChannel(long blockPos, String name) {
        ClientPacketDistributor.sendToServer(new BayCreateChannelPayload(blockPos, name));
    }

    public static void bayBindChannel(long blockPos, UUID channelId) {
        ClientPacketDistributor.sendToServer(new BayBindChannelPayload(blockPos, channelId));
    }

    public static void bayUnbindChannel(long blockPos) {
        ClientPacketDistributor.sendToServer(new BayUnbindChannelPayload(blockPos));
    }

    public static void interfaceBindChannel(long blockPos, UUID channelId) {
        ClientPacketDistributor.sendToServer(new InterfaceBindChannelPayload(blockPos, channelId));
    }

    public static void interfaceUnbind(long blockPos) {
        ClientPacketDistributor.sendToServer(new InterfaceUnbindPayload(blockPos));
    }

    public static void interfaceSetMode(long blockPos, int mode) {
        ClientPacketDistributor.sendToServer(new InterfaceSetModePayload(blockPos, mode));
    }

    public static void interfaceSetAutoPickup(long blockPos, boolean enabled) {
        ClientPacketDistributor.sendToServer(new InterfaceSetAutoPickupPayload(blockPos, enabled));
    }

    public static void interfaceSetPickupRadius(long blockPos, int radius) {
        ClientPacketDistributor.sendToServer(new InterfaceSetPickupRadiusPayload(blockPos, radius));
    }

    public static void interfaceSetFilterMode(long blockPos, int filterMode) {
        ClientPacketDistributor.sendToServer(new InterfaceSetFilterModePayload(blockPos, filterMode));
    }

    public static void interfaceFilterAdd(long blockPos) {
        ClientPacketDistributor.sendToServer(new InterfaceFilterAddPayload(blockPos));
    }

    public static void interfaceFilterAddName(long blockPos, String registryName) {
        ClientPacketDistributor.sendToServer(new InterfaceFilterAddNamePayload(blockPos, registryName));
    }

    public static void interfaceFilterRemove(long blockPos, int index) {
        ClientPacketDistributor.sendToServer(new InterfaceFilterRemovePayload(blockPos, index));
    }
}
