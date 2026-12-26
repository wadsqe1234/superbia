package com.superbia.mixin;

import com.superbia.event.AntiDisarm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Upstream MixinInventorySetItem's anti-disarm half. The fixed-mode guard is intentionally not
 * included until FixedMode and its remaining inventory mixins are migrated.
 */
@Mixin(Inventory.class)
public abstract class MixinInventoryAntiDisarm {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "setItem(ILnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void superbia$guardForcedDisarm(int slot, ItemStack stack, CallbackInfo ci) {
        if (!(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Inventory inventory = (Inventory) (Object) this;
        ItemStack old = inventory.getItem(slot);
        if (AntiDisarm.shouldBlockClear(serverPlayer, old, stack)) {
            ci.cancel();
        }
    }
}
