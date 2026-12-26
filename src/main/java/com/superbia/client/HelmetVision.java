package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * 傲慢头盔（单件）：熔岩下视野清晰（顺带细雪）。
 *
 * <p>做法参考成熟实现的通用手法：服务端不参与，纯客户端在
 * {@link ViewportEvent.RenderFog} 里判断——镜头在熔岩（{@link FogType#LAVA}）或细雪
 * （{@link FogType#POWDER_SNOW}）中且玩家戴着傲慢头盔时，把近平面推到镜头后面
 * （-8）、远平面放宽到 96（不超过实际渲染距离），再取消事件，让原版那层浓雾不再绘制。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class HelmetVision {
    private HelmetVision() {}

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Camera camera = event.getCamera();
        if (!(camera.entity() instanceof Player player)) {
            return;
        }
        if (!player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())) {
            return;
        }
        FogType type = camera.getFluidInCamera();
        if (type != FogType.LAVA && type != FogType.POWDER_SNOW) {
            return;
        }
        // 26.1.2: GameRenderer#getRenderDistance was removed; the renderer itself feeds
        // getEffectiveRenderDistance() in chunks into FogRenderer#setupFog. FogData distances
        // are in blocks. RenderFog is no longer cancellable, so write the full fog volume:
        // environmental distances plus the sky/cloud ends that lava/snow pushed down to 1-2.
        float far = Math.min(96.0F, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0F);
        event.setNearPlaneDistance(-8.0F);
        event.setFarPlaneDistance(far);
        event.getFogData().skyEnd = far;
        event.getFogData().cloudEnd = far;
    }
}
