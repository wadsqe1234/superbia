package com.superbia;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;

@Mod(Superbia.MODID)
public class Superbia {
    public static final String MODID = "superbia";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Superbia(IEventBus modEventBus, net.neoforged.fml.ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, SuperbiaConfig.SPEC);
        NeoForge.EVENT_BUS.register(this);

        // P3 foundational slice. Gameplay/content registries are added here only after
        // their owning classes and target-version codecs are migrated and verified.
        ModItems.ITEMS.register(modEventBus);
        ModItems.CREATIVE_TABS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlocks.BLOCK_ENTITIES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        com.superbia.bomb.NukeTicketTypes.TICKET_TYPES.register(modEventBus);
        ModRecipes.RECIPE_TYPES.register(modEventBus);
        ModRecipes.RECIPE_SERIALIZERS.register(modEventBus);
        com.superbia.progress.ModCriteria.TRIGGERS.register(modEventBus);
        modEventBus.addListener(com.superbia.guide.GuideNetworking::onRegisterPayloads);
        modEventBus.addListener(com.superbia.ChestFlightNetworking::onRegisterPayloads);
        modEventBus.addListener(com.superbia.FixedModeNetworking::onRegisterPayloads);
        modEventBus.addListener(com.superbia.AdvancedTotemNetworking::onRegisterPayloads);
        NeoForge.EVENT_BUS.addListener(com.superbia.guide.GuideNetworking::onAddReloadListener);
        NeoForge.EVENT_BUS.addListener(com.superbia.guide.GuideNetworking::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(com.superbia.compat.PrideCraftingRecipeSync::onDatapackSync);
        // Protected drops (ImmortalItems marks them invulnerable) must not be carried away by explosions.
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,
                event -> event.getAffectedEntities().removeIf(entity ->
                        entity instanceof net.minecraft.world.entity.item.ItemEntity item && item.isInvulnerable()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent event) ->
                com.superbia.command.FixedModeCommand.register(event.getDispatcher()));
        // Development-only test entities, their attributes and debug kill-test command.
        if (DevFlags.DEBUG_TOOLS) {
            modEventBus.addListener(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent.class, event -> {
                var attrs = net.minecraft.world.entity.Mob.createMobAttributes()
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 20.0)
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0.25)
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 1.0)
                        .build();
                event.put(ModEntities.MIRROR_DUMMY.get(), attrs);
                event.put(ModEntities.ENERGY_DUMMY.get(), attrs);
            });
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent event) ->
                    com.superbia.command.KillTestCommand.register(event.getDispatcher()));
        }
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("{} server starting", MODID);
    }
}
