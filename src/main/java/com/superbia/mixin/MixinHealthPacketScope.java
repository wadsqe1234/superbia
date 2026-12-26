package com.superbia.mixin;

import com.superbia.client.ClientArmorCheck;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 血量包处理期间放行客户端血量钳制。 */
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
