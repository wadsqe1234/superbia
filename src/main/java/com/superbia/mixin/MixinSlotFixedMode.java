package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Normal container-screen clicks cannot pick up from, or place into, a fixed-mode locked slot. */
@Mixin(Slot.class)
public abstract class MixinSlotFixedMode {
    @Inject(method = "mayPickup(Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
        Slot self = (Slot) (Object) this;
        if (self.container instanceof Inventory inventory && inventory.player == player
                && FixedMode.isLockedSlot(player, self.getContainerSlot())) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockPlacement(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Slot self = (Slot) (Object) this;
        if (self.container instanceof Inventory inventory
                && FixedMode.isLockedSlot(inventory.player, self.getContainerSlot())) {
            cir.setReturnValue(false);
        }
    }
}
