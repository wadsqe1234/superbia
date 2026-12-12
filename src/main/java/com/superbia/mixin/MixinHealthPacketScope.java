package com.superbia.mixin;

import com.superbia.client.ClientArmorCheck;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给"服务端下发血量包"的处理过程打一个作用域标记。
 *
 * <p>客户端血量钳制（{@link MixinLocalHealthClamp}）只应在"其它代码直接改写本地血量"时生效；
 * 服务端血量包是权威值，必须原样生效，否则会掩盖真正的死亡。</p>
 */
@Mixin(ClientPacketListener.class)
public abstract class MixinHealthPacketScope {

    @Inject(method = "handleSetHealth", at = @At("HEAD"), require = 0)
    private void superbia$beginServerHealth(ClientboundSetHealthPacket packet, CallbackInfo ci) {
        ClientArmorCheck.serverHealthUpdate = true;
    }

    @Inject(method = "handleSetHealth", at = @At("RETURN"), require = 0)
    private void superbia$endServerHealth(ClientboundSetHealthPacket packet, CallbackInfo ci) {
        ClientArmorCheck.serverHealthUpdate = false;
    }
}
