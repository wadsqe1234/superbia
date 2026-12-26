package com.superbia.mixin;

import com.superbia.event.FixedMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.1.2 moved setItemSlot into LivingEntity and routes both overloads through the three-argument
 * transaction-aware method. Guard equipment writes for ServerPlayers before EntityEquipment.set.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityFixedMode {
    @Inject(method = "setItemSlot(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardEquipmentSlot(EquipmentSlot slot, ItemStack stack, boolean insideTransaction,
                                                       CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer player)) {
            return;
        }
        int index = slot == EquipmentSlot.MAINHAND ? player.getInventory().getSelectedSlot()
                : slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? 36 + slot.getIndex() : 40;
        if (FixedMode.blocksReplace(player, index, stack)) {
            ci.cancel();
        }
    }
}
