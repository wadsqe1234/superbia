package com.superbia.mixin;

import com.superbia.item.ArtificialBedrockArmorItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Target 26.1.2 drives Elytra flight through the vanilla {@code DataComponents.GLIDER} component.
 * The glider check refuses to glide when the item is one hit from breaking, and
 * {@code updateFallFlying} hard-codes {@code hurtAndBreak(1, ...)} every 20 ticks. The
 * Artificial Bedrock Chestplate keeps its durability when merged with an Elytra, so allow its
 * merged glider regardless of remaining durability and skip only that glide durability tick.
 */
@Mixin(LivingEntity.class)
public abstract class MixinArtificialBedrockElytra {
    @Inject(method = "canGlideUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void superbia$allowMergedElytraGlide(ItemStack stack, EquipmentSlot slot,
                                                        CallbackInfoReturnable<Boolean> cir) {
        if (slot == EquipmentSlot.CHEST && ArtificialBedrockArmorItem.hasElytra(stack)) {
            cir.setReturnValue(true);
        }
    }

    @Redirect(method = "updateFallFlying()V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"),
            require = 1)
    private void superbia$skipMergedElytraDurability(ItemStack stack, int amount,
                                                     LivingEntity owner, EquipmentSlot slot) {
        if (ArtificialBedrockArmorItem.hasElytra(stack)) {
            return;
        }
        stack.hurtAndBreak(amount, owner, slot);
    }
}
