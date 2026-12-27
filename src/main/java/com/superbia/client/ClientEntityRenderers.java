package com.superbia.client;

import com.superbia.ModEntities;
import com.superbia.Superbia;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.world.entity.EntityType;

/** Client-only renderer registrations for migrated projectiles. */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ClientEntityRenderers {
    private ClientEntityRenderers() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.DARK_MATTER_ARROW.get(), DarkMatterArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.SUPERBIA_ARROW.get(), SuperbiaArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.BLACK_HOLE.get(), BlackHoleRenderer::new);
        event.registerEntityRenderer(ModEntities.ANNIHILATION_BOMB.get(), AnnihilationBombRenderer::new);
        // Target-native replacement for the legacy ThrownTridentRenderer getTextureLocation mixin.
        event.registerEntityRenderer(EntityType.TRIDENT, DarkMatterThrownTridentRenderer::new);
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.ORIGIN_ANALYST_BE.get(), OriginAnalystRenderer::new);
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.PRIDE_COMPRESSOR_BE.get(), PrideCompressorRenderer::new);
        event.registerBlockEntityRenderer(com.superbia.ModBlocks.DARK_MATTER_LAB_BE.get(), DarkMatterLabRenderer::new);
        if (com.superbia.DevFlags.DEBUG_TOOLS) {
            event.registerEntityRenderer(ModEntities.MIRROR_DUMMY.get(), net.minecraft.client.renderer.entity.CowRenderer::new);
            event.registerEntityRenderer(ModEntities.ENERGY_DUMMY.get(), net.minecraft.client.renderer.entity.CowRenderer::new);
        }
    }
}
