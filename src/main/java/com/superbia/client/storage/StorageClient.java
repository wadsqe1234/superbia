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
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Client-side bridge between storage payload handlers, the shared {@link StorageClientState} and the
 * open screens. Only loaded on the physical client (payload handlers run after enqueueWork there).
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
        BlackholeInterfaceScreen.onInfo(payload);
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
            PacketDistributor.sendToServer(new StorageSubscribePayload(channelId));
        }
    }

    // ------------------------------------------------------------------ outgoing C2S helpers

    public static void openStorageTerminalRequest() {
        PacketDistributor.sendToServer(StorageOpenRequestPayload.INSTANCE);
    }

    public static void requestChannelList() {
        STATE.lastRequestId = ++nextRequestId;
        PacketDistributor.sendToServer(new StorageChannelListRequestPayload(nextRequestId));
    }

    public static void subscribe(UUID channelId) {
        STATE.phase = StorageClientState.SyncPhase.WAITING_HEADER;
        PacketDistributor.sendToServer(new StorageSubscribePayload(channelId));
    }

    public static void unsubscribe(UUID channelId) {
        PacketDistributor.sendToServer(new StorageUnsubscribePayload(channelId));
    }

    /** Asks the server to remove the current binding of the reader that owns this terminal menu. */
    public static void unbindReader() {
        PacketDistributor.sendToServer(StorageReaderUnbindPayload.INSTANCE);
    }

    /** Hotkey path: asks the server to use the portable reader found in the player's inventory. */
    public static void openPortableReaderFromInventory() {
        PacketDistributor.sendToServer(StorageKeyOpenPayload.INSTANCE);
    }

    public static void deposit(UUID channelId, boolean single) {
        PacketDistributor.sendToServer(new StorageDepositPayload(channelId, single));
    }

    public static void extract(UUID channelId, int typeId, int amount) {
        PacketDistributor.sendToServer(new StorageExtractPayload(channelId, typeId, amount));
    }

    public static void quickWithdraw(UUID channelId, int typeId) {
        PacketDistributor.sendToServer(new StorageQuickWithdrawPayload(channelId, typeId));
    }

    public static void quickDeposit(UUID channelId, int inventorySlot) {
        PacketDistributor.sendToServer(new StorageQuickDepositPayload(channelId, inventorySlot));
    }

    public static void requestManageInfo(UUID channelId) {
        PacketDistributor.sendToServer(new StorageManageInfoRequestPayload(channelId));
    }

    /** Asks the server to replace the terminal menu with the crafting menu bound to {@code channelId}. */
    public static void renameChannel(UUID channelId, String name) {
        PacketDistributor.sendToServer(new StorageRenameChannelPayload(channelId, name));
    }

    public static void setAccessMode(UUID channelId, boolean publicAccess) {
        PacketDistributor.sendToServer(new StorageSetAccessModePayload(channelId, publicAccess));
    }

    public static void whitelistAdd(UUID channelId, String playerName) {
        PacketDistributor.sendToServer(new StorageWhitelistAddPayload(channelId, playerName));
    }

    public static void whitelistRemove(UUID channelId, UUID targetUuid) {
        PacketDistributor.sendToServer(new StorageWhitelistRemovePayload(channelId, targetUuid));
    }

    public static void deleteChannel(UUID channelId) {
        PacketDistributor.sendToServer(new StorageDeleteChannelPayload(channelId));
    }

    public static void bayCreateChannel(long blockPos, String name) {
        PacketDistributor.sendToServer(new BayCreateChannelPayload(blockPos, name));
    }

    public static void bayBindChannel(long blockPos, UUID channelId) {
        PacketDistributor.sendToServer(new BayBindChannelPayload(blockPos, channelId));
    }

    public static void bayUnbindChannel(long blockPos) {
        PacketDistributor.sendToServer(new BayUnbindChannelPayload(blockPos));
    }

    public static void interfaceBindChannel(long blockPos, UUID channelId) {
        PacketDistributor.sendToServer(new InterfaceBindChannelPayload(blockPos, channelId));
    }

    public static void interfaceUnbind(long blockPos) {
        PacketDistributor.sendToServer(new InterfaceUnbindPayload(blockPos));
    }

    public static void interfaceSetMode(long blockPos, int mode) {
        PacketDistributor.sendToServer(new InterfaceSetModePayload(blockPos, mode));
    }

    public static void interfaceSetAutoPickup(long blockPos, boolean enabled) {
        PacketDistributor.sendToServer(new InterfaceSetAutoPickupPayload(blockPos, enabled));
    }

    public static void interfaceSetPickupRadius(long blockPos, int radius) {
        PacketDistributor.sendToServer(new InterfaceSetPickupRadiusPayload(blockPos, radius));
    }

    public static void interfaceSetFilterMode(long blockPos, int filterMode) {
        PacketDistributor.sendToServer(new InterfaceSetFilterModePayload(blockPos, filterMode));
    }

    public static void interfaceFilterAdd(long blockPos) {
        PacketDistributor.sendToServer(new InterfaceFilterAddPayload(blockPos));
    }

    public static void interfaceFilterAddName(long blockPos, String registryName) {
        PacketDistributor.sendToServer(new InterfaceFilterAddNamePayload(blockPos, registryName));
    }

    public static void interfaceFilterRemove(long blockPos, int index) {
        PacketDistributor.sendToServer(new InterfaceFilterRemovePayload(blockPos, index));
    }
}
