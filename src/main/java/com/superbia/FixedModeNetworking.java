package com.superbia;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registration of the fixed-mode toggle intent. */
public final class FixedModeNetworking {
    private FixedModeNetworking() {}

    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Payloads {
        private Payloads() {}

        @SubscribeEvent
        public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToServer(FixedModeTogglePayload.TYPE, FixedModeTogglePayload.CODEC,
                    FixedModeTogglePayload::handle);
            registrar.playToServer(ChestFlightTogglePayload.TYPE, ChestFlightTogglePayload.CODEC,
                    ChestFlightTogglePayload::handle);
        }
    }
}
