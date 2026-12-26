package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Rejects right-click armor swapping before target Equippable.swapWithEquipmentSlot uses
 * copyAndClear on the held/equipped stacks. Target Equippable is a record and returns
 * InteractionResult directly.
 */
@Mixin(Equippable.class)
public abstract class MixinEquippableFixedMode {
    @Inject(method = "swapWithEquipmentSlot(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockDirectEquip(ItemStack inHand, Player player,
                                                    CallbackInfoReturnable<InteractionResult> cir) {
        EquipmentSlot slot = player.getEquipmentSlotForItem(inHand);
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                && FixedMode.isLockedSlot(player, 36 + slot.getIndex())) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
