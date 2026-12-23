package com.superbia.mixin;

import com.superbia.event.FixedMode;
import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guards player-level writes/drops and scopes the only fixed-mode exception to real death drops. */
@Mixin(Player.class)
public abstract class MixinPlayerFixedMode {
    @Inject(method = "setItemSlot(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardEquipmentSlot(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer player)) {
            return;
        }
        int index = slot == EquipmentSlot.MAINHAND ? player.getInventory().selected
                : slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? 36 + slot.getIndex() : 40;
        if (FixedMode.blocksReplace(player, index, stack)) {
            ci.cancel();
        }
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardDrop(ItemStack stack, boolean dropAround, boolean includeThrowerName,
                                             CallbackInfoReturnable<ItemEntity> cir) {
        if (FixedMode.blocksLiveStack((Player) (Object) this, stack)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardDrop(ItemStack stack, boolean dropAround,
                                             CallbackInfoReturnable<ItemEntity> cir) {
        if (FixedMode.blocksLiveStack((Player) (Object) this, stack)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "dropEquipment()V", at = @At("HEAD"))
    private void superbia$fixedModeBeginCommittedDeathDrops(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && SuperbiaSetGuard.isDeathCommitted(player)) {
            FixedMode.beginDeathDrop(player);
        }
    }

    @Inject(method = "dropEquipment()V", at = @At("RETURN"))
    private void superbia$fixedModeEndCommittedDeathDrops(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            FixedMode.endDeathDrop(player);
        }
    }
}
