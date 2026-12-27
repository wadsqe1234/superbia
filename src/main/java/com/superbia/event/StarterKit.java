package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.SuperbiaConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Gives the starter private terminal once per player when the first join flag is absent. */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StarterKit {
    private StarterKit() {}

    private static final String FLAG = "superbia_starter_given";

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        var player = event.getEntity();
        if (player.level().isClientSide() || !SuperbiaConfig.giveStarterTerminal()) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        if (data.getBooleanOr(FLAG, false)) {
            return;
        }
        ItemStack stack = new ItemStack(ModItems.PRIDE_TERMINAL.get());
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        data.putBoolean(FLAG, true);
    }
}
