package com.superbia.client;

import com.superbia.ModParticles;
import com.superbia.Superbia;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** Client factories for projectiles' critical-hit trail particles. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ClientParticleProviders {
    private ClientParticleProviders() {}

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.STEEL_CRIT.get(), SteelCritParticle.Provider::new);
        event.registerSpriteSet(ModParticles.VIOLET_CRIT.get(), VioletCritParticle.Provider::new);
    }
}
