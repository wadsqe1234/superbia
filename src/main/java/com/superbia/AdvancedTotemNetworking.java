package com.superbia;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Mod-bus registration of the advanced totem HUD activation marker. */
public final class AdvancedTotemNetworking {
    private AdvancedTotemNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(AdvancedTotemFlashPayload.TYPE, AdvancedTotemFlashPayload.CODEC,
                AdvancedTotemFlashPayload::handle);
    }
}
