package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scopes fixed-mode removal allowance to the target's real death equipment-drop phase. */
@Mixin(Player.class)
public abstract class MixinPlayerFixedMode {
    @Inject(method = "dropEquipment(Lnet/minecraft/server/level/ServerLevel;)V", at = @At("HEAD"))
    private void superbia$fixedModeBeginDeathDrops(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            // The upstream committed-death guard is not migrated; only actual vanilla death
            // equipment drops reach this method, including keepInventory=false inventory.dropAll.
            FixedMode.beginDeathDrop(player);
        }
    }

    @Inject(method = "dropEquipment(Lnet/minecraft/server/level/ServerLevel;)V", at = @At("RETURN"))
    private void superbia$fixedModeEndDeathDrops(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            FixedMode.endDeathDrop(player);
        }
    }
}
