package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Right-click armour/elytra swapping clears both stacks before calling setItemSlot. Reject the
 * swap before those copyAndClear side effects when the target armour slot is fixed.
 */
@Mixin(Equipable.class)
public interface MixinEquipableFixedMode {
    @Inject(method = "swapWithEquipmentSlot", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockDirectEquip(Item item, Level level, Player player,
                                                    InteractionHand hand,
                                                    CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack held = player.getItemInHand(hand);
        EquipmentSlot slot = player.getEquipmentSlotForItem(held);
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                && FixedMode.isLockedSlot(player, 36 + slot.getIndex())) {
            cir.setReturnValue(InteractionResultHolder.fail(held));
        }
    }
}
