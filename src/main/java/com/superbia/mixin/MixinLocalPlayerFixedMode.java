package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client prediction: never remove a fixed-mode locked selected stack when the drop key is pressed. */
@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayerFixedMode {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockClientDrop(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (FixedMode.isLockedSlot(player, player.getInventory().getSelectedSlot())) {
            cir.setReturnValue(false);
        }
    }
}
