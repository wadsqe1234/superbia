package com.superbia;

import com.superbia.Superbia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 注册改良型不死图腾 HUD 动画提示载荷（模组总线）。 */
public final class AdvancedTotemNetworking {
    private AdvancedTotemNetworking() {}

    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Payloads {
        private Payloads() {}

        @SubscribeEvent
        public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(AdvancedTotemFlashPayload.TYPE, AdvancedTotemFlashPayload.CODEC,
                    AdvancedTotemFlashPayload::handle);
        }
    }
}
