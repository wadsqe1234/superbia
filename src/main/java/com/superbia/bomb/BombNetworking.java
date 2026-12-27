package com.superbia.bomb;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the five annihilation-bomb protocol payloads under the shared protocol version "1". */
public final class BombNetworking {
    private BombNetworking() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(OpenBombScreenPayload.TYPE, OpenBombScreenPayload.CODEC,
                OpenBombScreenPayload::handle);
        registrar.playToServer(BombLaunchPayload.TYPE, BombLaunchPayload.CODEC,
                BombLaunchPayload::handle);
        registrar.playToClient(NukeStrikePayload.TYPE, NukeStrikePayload.CODEC,
                NukeStrikePayload::handle);
        registrar.playToClient(NukeDetonatePayload.TYPE, NukeDetonatePayload.CODEC,
                NukeDetonatePayload::handle);
        registrar.playToClient(NukeDamageEndPayload.TYPE, NukeDamageEndPayload.CODEC,
                NukeDamageEndPayload::handle);
    }
}
