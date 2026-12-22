package com.superbia.storage;

import com.superbia.Superbia;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Game-bus events driving the storage runtime (server side only). */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StorageEvents {
    private StorageEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        StorageManager.get(event.getServer()).tick();
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StorageManager manager = StorageManager.getIfPresent(player.serverLevel().getServer());
            if (manager != null) {
                manager.onLogin(player);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            StorageManager manager = StorageManager.getIfPresent(player.serverLevel().getServer());
            if (manager != null) {
                manager.onLogout(player);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        StorageManager.onServerStopped(event.getServer());
    }
}
