package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * 客户端观感层（仅剩受击音效）。
 *
 * <p>受击**动画**已改由 {@code MixinClientPacketListener} 在
 * {@code handleHurtAnimation} 入口直接丢弃包 —— 比"收到后逐帧清 hurtTime"更彻底，
 * 所以这里不再需要 {@code RenderFrameEvent} / {@code ClientTickEvent} 的清理逻辑。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ClientGuard {
    private ClientGuard() {}

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    /** 四件套是否齐全。 */
    private static boolean fullSet(LocalPlayer p) {
        return p != null
                && p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && p.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && p.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && p.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    // ---------------------------------------------------------------- 受击音效
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        LocalPlayer p = player();
        if (!fullSet(p)) {
            return;
        }
        String path = event.getOriginalSound().getLocation().getPath();
        if (!path.startsWith("entity.player.hurt") && !path.startsWith("entity.player.death")) {
            return;
        }
        // 只有自己的受击音（距离 ≈ 0）才静音，不误伤周围玩家
        Vec3 pos = new Vec3(event.getOriginalSound().getX(), event.getOriginalSound().getY(),
                event.getOriginalSound().getZ());
        if (pos.distanceToSqr(p.position()) > 4.0D) {
            return;
        }
        event.setSound(null);
    }
}
