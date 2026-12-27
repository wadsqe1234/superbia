package com.superbia.storage;

import com.superbia.client.storage.StorageClient;
import com.superbia.storage.net.BayBindChannelPayload;
import com.superbia.storage.net.BayCreateChannelPayload;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.BayUnbindChannelPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Protocol slice for the drive-array bay screen: three C2S bay actions, S2C bay info and the shared
 * feedback codec. The rest of the storage payloads are registered together with their own services.
 */
public final class DriveArrayNetworking {
    private DriveArrayNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(BayCreateChannelPayload.TYPE, BayCreateChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageBayService.handleCreateChannel(player, payload.blockPos(), payload.name());
                    }
                }));
        registrar.playToServer(BayBindChannelPayload.TYPE, BayBindChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageBayService.handleBindChannel(player, payload.blockPos(), payload.channelId());
                    }
                }));
        registrar.playToServer(BayUnbindChannelPayload.TYPE, BayUnbindChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageBayService.handleUnbindChannel(player, payload.blockPos());
                    }
                }));
        registrar.playToClient(BayInfoPayload.TYPE, BayInfoPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onBayInfo(payload)));
        registrar.playToClient(StorageFeedbackPayload.TYPE, StorageFeedbackPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onFeedback(payload)));
    }
}
