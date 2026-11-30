package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 穿齐傲慢盔甲的玩家：**受击动画包直接丢弃**（自己看自己、别人看这个人，都不抖）。
 *
 * <h2>原理</h2>
 * 1.21 的受击动画是独立数据包 {@link ClientboundHurtAnimationPacket}，
 * 客户端在 {@code LivingEntity#animateHurt} 里把 {@code hurtTime/hurtDuration} 置为 10。
 * 在 {@code handleHurtAnimation} 入口取消，包**从未生效**，不需要逐帧清理。
 *
 * <h2>为什么客户端能判断"对方穿齐了"</h2>
 * 盔甲是**同步**的：其它玩家的四件装备在本客户端里有完整副本，
 * 直接读 {@link LivingEntity#getItemBySlot} 即可，无需任何额外网络包。
 *
 * <h2>安全措施</h2>
 * <ul>
 *   <li>只对 {@code LivingEntity} 生效（玩家模型 / 生物都覆盖，但只有穿齐傲慢甲才取消）；</li>
 *   <li>找不到实体（未加载/其它维度/已移除）时**不拦截**，按原版表现；</li>
 *   <li>{@code require = 0}：注入失败时降级为原版表现。</li>
 * </ul>
 */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListener {

    @Inject(method = "handleHurtAnimation", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$skipArmoredHurtAnimation(ClientboundHurtAnimationPacket packet, CallbackInfo ci) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Entity entity = level.getEntity(packet.id());
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        if (!wearsFullSet(living)) {
            return;
        }
        ci.cancel();
    }

    private static boolean wearsFullSet(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && entity.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && entity.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && entity.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }
}
