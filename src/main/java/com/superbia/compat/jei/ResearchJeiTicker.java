package com.superbia.compat.jei;

import com.superbia.Superbia;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 客户端定时刷新 JEI 的研发隐藏状态（解锁变化后 1 秒内生效）。 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ResearchJeiTicker {
    private ResearchJeiTicker() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && player.tickCount % 20 == 0) {
            ResearchJeiFilter.refresh();
        }
    }
}
