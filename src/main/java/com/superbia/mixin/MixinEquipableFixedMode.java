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
 * Target 26 Equippable is a component record with swapWithEquipmentSlot(ItemStack, Player).
 * Reject right-click armor/elytra swapping before copyAndClear side effects when the target
 * humanoid armor inventory slot is fixed.
 */
@Mixin(Equippable.class)
public abstract class MixinEquipableFixedMode {
    @Inject(method = "swapWithEquipmentSlot(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockDirectEquip(ItemStack held, Player player, CallbackInfoReturnable<InteractionResult> cir) {
        EquipmentSlot slot = player.getEquipmentSlotForItem(held);
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                && FixedMode.isLockedSlot(player, 36 + slot.getIndex())) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
