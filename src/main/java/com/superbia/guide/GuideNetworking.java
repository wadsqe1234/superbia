package com.superbia.guide;

import com.superbia.Superbia;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Server-side guidebook loading and synchronization. Registers both {@link GuideSyncPayload} and
 * {@link OpenTerminalPayload} (the latter opens the client {@code TerminalScreen}), adds the
 * datapack reload listener and pushes the visible guide entries on join and reload.
 */
public final class GuideNetworking {
    private GuideNetworking() {}

    /** Mod bus: register the guidebook data payload (protocol version 1, as upstream). */
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(GuideSyncPayload.TYPE, GuideSyncPayload.CODEC, GuideSyncPayload::handle);
        registrar.playToClient(OpenTerminalPayload.TYPE, OpenTerminalPayload.CODEC, OpenTerminalPayload::handle);
    }

    /** Server reload: parse data/superbia/guidebook/*.json through the target Identifier codec. */
    public static void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(Superbia.MODID, "guidebook"),
                new GuideReloadListener());
    }

    /** Game bus: send all visible server entries on join and after datapack reloads. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        GuideSyncPayload payload = GuideSyncPayload.ofServerData();
        event.getRelevantPlayers().forEach(player -> player.connection.send(payload));
    }
}
