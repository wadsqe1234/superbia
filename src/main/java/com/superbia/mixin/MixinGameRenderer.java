package com.superbia.mixin;

import com.superbia.ModItems;
import com.superbia.client.TotemActivationState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Swaps the vanilla totem activation icon only for the short-lived marker sent by our server. */
@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {
    @ModifyVariable(method = "displayItemActivation(Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), argsOnly = true, require = 1)
    private ItemStack superbia$advancedTotemActivationIcon(ItemStack original) {
        if (TotemActivationState.consumeAdvancedTotem()) {
            return new ItemStack(ModItems.ADVANCED_UNDYING_TOTEM.get());
        }
        return original;
    }
}
