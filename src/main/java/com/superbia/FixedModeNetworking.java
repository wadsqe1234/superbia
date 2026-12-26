package com.superbia;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the server-validated fixed-mode toggle intent independently from chest flight. */
public final class FixedModeNetworking {
    private FixedModeNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(FixedModeTogglePayload.TYPE, FixedModeTogglePayload.CODEC,
                FixedModeTogglePayload::handle);
    }
}
