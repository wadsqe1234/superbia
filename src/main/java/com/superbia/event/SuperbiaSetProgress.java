package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.progress.ModCriteria;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fires the full_superbia_set advancement criterion when a server player first completes the
 * armor set. Extracted from the upstream SuperbiaSetGuard tick while its combat guard system is
 * not yet migrated; only the strict four-piece check and deduplicated progression trigger live here.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SuperbiaSetProgress {
    private SuperbiaSetProgress() {}

    private static final Set<UUID> FULL_TRACKED = ConcurrentHashMap.newKeySet();

    public static boolean isFullSet(Player player) {
        return player != null
                && player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (isFullSet(player)) {
            if (FULL_TRACKED.add(player.getUUID())) {
                ModCriteria.FULL_SUPERBIA_SET.get().trigger(serverPlayer);
            }
        } else {
            FULL_TRACKED.remove(player.getUUID());
        }
    }
}
