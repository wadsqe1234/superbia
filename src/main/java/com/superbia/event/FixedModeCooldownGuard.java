package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.tag.ModTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Fixed-mode perk: Superbia equipment cannot be put on item cooldown while the mode is enabled. */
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
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || !stack.is(ModTags.ANTI_DISARM)) {
                    continue;
                }
                Item item = stack.getItem();
                if (player.getCooldowns().isOnCooldown(item)) {
                    player.getCooldowns().removeCooldown(item);
                }
            }
        }
    }
}
