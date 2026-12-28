package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Target vanilla {@code Wolf.canArmorAbsorb} still recognizes only the vanilla wolf armor item.
 * Extend that absorption check to our two custom wolf armors; equipping, shearing and rendering
 * already go through the generic {@code Equippable} pipeline in this version.
 */
@Mixin(Wolf.class)
public abstract class MixinWolfArtificialBedrockArmor {

    @Inject(method = "canArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$recognizeCustomWolfArmor(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        Wolf self = (Wolf) (Object) this;
        if (source != null && !source.is(DamageTypeTags.BYPASSES_WOLF_ARMOR)
                && isCustomWolfArmor(self.getBodyArmorItem())) {
            cir.setReturnValue(true);
        }
    }

    private static boolean isCustomWolfArmor(ItemStack stack) {
        return stack.is(ModItems.ARTIFICIAL_BEDROCK_WOLF_ARMOR.get())
                || stack.is(ModItems.SUPERBIA_WOLF_ARMOR.get());
    }
}
