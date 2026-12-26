package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.tag.ModTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Fixed-mode perk: qualifying equipment cannot remain on item cooldown while the mode is enabled. */
@EventBusSubscriber(modid = Superbia.MODID)
public final class FixedModeCooldownGuard {
    private FixedModeCooldownGuard() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!FixedMode.isEnabled(player)) {
                continue;
            }
            var inventory = player.getInventory();
            // Target inventories separate equipment from the main list; slots 0..40 still expose
            // main inventory, armor and offhand through getItem.
            for (int slot = 0; slot <= 40; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || !stack.is(ModTags.ANTI_DISARM)) {
                    continue;
                }
                var cooldowns = player.getCooldowns();
                if (cooldowns.isOnCooldown(stack)) {
                    // 26.1.2 removed removeCooldown(Item); cooldowns are keyed by their group id.
                    cooldowns.removeCooldown(cooldowns.getCooldownGroup(stack));
                }
            }
        }
    }
}
