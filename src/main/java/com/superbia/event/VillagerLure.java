package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 村民倾倒核心的**手持吸引**效果。
 *
 * <p>玩家主手或副手持有时，每 10 tick 让 16 格内的村民朝玩家走一段
 * （效果类似手持小麦吸引牛），村民会主动寻路跟过来。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class VillagerLure {
    private static final double RANGE = 16.0;
    private static final int INTERVAL = 10;

    private VillagerLure() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (player.tickCount % INTERVAL != 0) {
            return;
        }
        if (!holdsCore(player)) {
            return;
        }
        for (Villager villager : player.level().getEntitiesOfClass(Villager.class,
                player.getBoundingBox().inflate(RANGE))) {
            if (villager.isBaby() || villager.isSleeping()) {
                continue;
            }
            villager.getNavigation().moveTo(player, 1.0D);
        }
    }

    private static boolean holdsCore(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        return main.is(ModItems.PRIDE_EMERALD_CORE.get()) || off.is(ModItems.PRIDE_EMERALD_CORE.get());
    }
}
