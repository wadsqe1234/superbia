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
        // JEI 未安装时绝不能触碰 ResearchJeiFilter（它引用了 JEI 的类）
        if (!net.neoforged.fml.ModList.get().isLoaded("jei")) {
            return;
        }
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && player.tickCount % 20 == 0) {
            try {
                ResearchJeiFilter.refresh();
            } catch (NoClassDefFoundError ignored) {
                // JEI 在运行期被卸载/未就绪时静默跳过
            }
        }
    }
}
