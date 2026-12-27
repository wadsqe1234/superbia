package com.superbia.storage;

import com.superbia.client.storage.StorageClient;
import com.superbia.storage.net.InterfaceBindChannelPayload;
import com.superbia.storage.net.InterfaceFilterAddNamePayload;
import com.superbia.storage.net.InterfaceFilterAddPayload;
import com.superbia.storage.net.InterfaceFilterRemovePayload;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.InterfaceSetAutoPickupPayload;
import com.superbia.storage.net.InterfaceSetFilterModePayload;
import com.superbia.storage.net.InterfaceSetModePayload;
import com.superbia.storage.net.InterfaceSetPickupRadiusPayload;
import com.superbia.storage.net.InterfaceUnbindPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Protocol slice for the black-hole interface configuration screen: nine C2S actions and S2C info.
 * Terminal/reader payloads and channel management remain in their own migration slices.
 */
public final class InterfaceNetworking {
    private InterfaceNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(InterfaceBindChannelPayload.TYPE, InterfaceBindChannelPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleBind(player, payload.pos(), payload.channelId());
                    }
                }));
        registrar.playToServer(InterfaceUnbindPayload.TYPE, InterfaceUnbindPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleUnbind(player, payload.pos());
                    }
                }));
        registrar.playToServer(InterfaceSetModePayload.TYPE, InterfaceSetModePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleSetMode(player, payload.pos(), payload.mode());
                    }
                }));
        registrar.playToServer(InterfaceSetAutoPickupPayload.TYPE, InterfaceSetAutoPickupPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleSetAutoPickup(player, payload.pos(), payload.enabled());
                    }
                }));
        registrar.playToServer(InterfaceSetPickupRadiusPayload.TYPE, InterfaceSetPickupRadiusPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleSetPickupRadius(player, payload.pos(), payload.radius());
                    }
                }));
        registrar.playToServer(InterfaceSetFilterModePayload.TYPE, InterfaceSetFilterModePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleSetFilterMode(player, payload.pos(), payload.filterMode());
                    }
                }));
        registrar.playToServer(InterfaceFilterAddPayload.TYPE, InterfaceFilterAddPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleFilterAdd(player, payload.pos());
                    }
                }));
        registrar.playToServer(InterfaceFilterAddNamePayload.TYPE, InterfaceFilterAddNamePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleFilterAddByName(player, payload.pos(), payload.registryName());
                    }
                }));
        registrar.playToServer(InterfaceFilterRemovePayload.TYPE, InterfaceFilterRemovePayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StorageInterfaceService.handleFilterRemove(player, payload.pos(), payload.index());
                    }
                }));
        registrar.playToClient(InterfaceInfoPayload.TYPE, InterfaceInfoPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> StorageClient.onInterfaceInfo(payload)));
    }
}
