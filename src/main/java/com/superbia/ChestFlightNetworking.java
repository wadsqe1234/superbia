package com.superbia;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers only the chestplate flight toggle from the upstream mixed fixed-mode networking.
 * Fixed-mode packets stay out until their server logic is migrated.
 */
public final class ChestFlightNetworking {
    private ChestFlightNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ChestFlightTogglePayload.TYPE, ChestFlightTogglePayload.CODEC,
                ChestFlightTogglePayload::handle);
    }
}
