package com.superbia.mixin;

import com.superbia.event.ArmorAbilities;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Superbia chestplate (players) and Starflow/Stellar animal armor (any LivingEntity) block newly
 * applied harmful and neutral effects at the source. Existing effects are swept by the server tick.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityEffects {

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$rejectNonBeneficialEffects(MobEffectInstance effect, Entity source,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if (effect == null || effect.getEffect().value().isBeneficial()) {
            return;
        }
        if (!((Object) this instanceof LivingEntity wearer)) {
            return;
        }
        if (!ArmorAbilities.allowsOnlyBeneficialEffects(wearer)) {
            return;
        }
        cir.setReturnValue(false);
    }
}
