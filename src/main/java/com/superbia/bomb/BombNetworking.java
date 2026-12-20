package com.superbia.bomb;

import com.superbia.Superbia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 注册湮灭弹界面的网络载荷（模组总线）。 */
public final class BombNetworking {
    private BombNetworking() {}

    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Payloads {
        private Payloads() {}

        @SubscribeEvent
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
}
