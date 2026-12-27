package com.superbia.storage;

import com.superbia.client.storage.StorageClient;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelListRequestPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeleteChannelPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageDepositPayload;
import com.superbia.storage.net.StorageExtractPayload;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Remaining storage protocol registrations: terminal open/list/subscribe/deposit/extract/manage
 * actions, desktop and portable reader actions, and the nine channel/reader S2C streams. Bay and
 * interface payloads are already registered by {@link DriveArrayNetworking} and
 * {@link InterfaceNetworking}; those IDs must not be registered again here.
 */
public final class StorageNetworking {
    private StorageNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(StorageOpenRequestPayload.TYPE, StorageOpenRequestPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleOpenRequest(player);
                    }
                }));
        registrar.playToServer(StorageChannelListRequestPayload.TYPE, StorageChannelListRequestPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleChannelListRequest(player, payload.requestId());
                    }
                }));
        registrar.playToServer(StorageSubscribePayload.TYPE, StorageSubscribePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleSubscribe(player, payload.channelId());
                    }
                }));
        registrar.playToServer(StorageUnsubscribePayload.TYPE, StorageUnsubscribePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleUnsubscribe(player, payload.channelId());
                    }
                }));
        registrar.playToServer(StorageDepositPayload.TYPE, StorageDepositPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleDeposit(player, payload.channelId(), payload.single());
                    }
                }));
        registrar.playToServer(StorageExtractPayload.TYPE, StorageExtractPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleExtract(player, payload.channelId(), payload.typeId(), payload.amount());
                    }
                }));
        registrar.playToServer(StorageQuickWithdrawPayload.TYPE, StorageQuickWithdrawPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleQuickWithdraw(player, payload.channelId(), payload.typeId());
                    }
                }));
        registrar.playToServer(StorageQuickDepositPayload.TYPE, StorageQuickDepositPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleQuickDeposit(player, payload.channelId(), payload.inventorySlot());
                    }
                }));
        registrar.playToServer(StorageManageInfoRequestPayload.TYPE, StorageManageInfoRequestPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleManageInfoRequest(player, payload.channelId());
                    }
                }));
        registrar.playToServer(StorageRenameChannelPayload.TYPE, StorageRenameChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleRename(player, payload.channelId(), payload.name());
                    }
                }));
        registrar.playToServer(StorageSetAccessModePayload.TYPE, StorageSetAccessModePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleSetAccessMode(player, payload.channelId(), payload.publicAccess());
                    }
                }));
        registrar.playToServer(StorageWhitelistAddPayload.TYPE, StorageWhitelistAddPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleWhitelistAdd(player, payload.channelId(), payload.playerName());
                    }
                }));
        registrar.playToServer(StorageWhitelistRemovePayload.TYPE, StorageWhitelistRemovePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleWhitelistRemove(player, payload.channelId(), payload.targetUuid());
                    }
                }));
        registrar.playToServer(StorageDeleteChannelPayload.TYPE, StorageDeleteChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageTerminalService.handleDeleteChannel(player, payload.channelId());
                    }
                }));
        registrar.playToServer(StorageReaderUnbindPayload.TYPE, StorageReaderUnbindPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ReaderBindingService.unbind(player, StorageTerminalService.requireTerminalMenu(player));
                    }
                }));
        registrar.playToServer(StorageKeyOpenPayload.TYPE, StorageKeyOpenPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                            && player.containerMenu instanceof InventoryMenu) {
                        ReaderBindingService.openFromInventory(player);
                    }
                }));

        registrar.playToClient(StorageChannelListPayload.TYPE, StorageChannelListPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onChannelList(payload)));
        registrar.playToClient(StorageHeaderPayload.TYPE, StorageHeaderPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onHeader(payload)));
        registrar.playToClient(StorageSnapshotChunkPayload.TYPE, StorageSnapshotChunkPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onChunk(payload)));
        registrar.playToClient(StorageSnapshotCompletePayload.TYPE, StorageSnapshotCompletePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onComplete(payload)));
        registrar.playToClient(StorageDeltaPayload.TYPE, StorageDeltaPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onDelta(payload)));
        registrar.playToClient(StorageChannelMetaPayload.TYPE, StorageChannelMetaPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onMeta(payload)));
        registrar.playToClient(StorageClosedPayload.TYPE, StorageClosedPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onClosed(payload)));
        registrar.playToClient(StorageWhitelistPayload.TYPE, StorageWhitelistPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onWhitelist(payload)));
        registrar.playToClient(StorageReaderStatePayload.TYPE, StorageReaderStatePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onReaderState(payload)));
    }
}
