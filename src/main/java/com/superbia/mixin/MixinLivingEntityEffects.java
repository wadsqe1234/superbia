package com.superbia.mixin;

import com.superbia.event.ArmorAbilities;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wearing the Superbia chestplate blocks newly applied harmful and neutral effects at the source. */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityEffects {

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$rejectNonBeneficialEffects(MobEffectInstance effect, Entity source,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if (effect == null || effect.getEffect().value().isBeneficial()) {
            return;
        }
        if (!((Object) this instanceof Player player)) {
            return;
        }
        if (!ArmorAbilities.isWearingSuperbiaChestplate(player)) {
            return;
        }
        cir.setReturnValue(false);
    }
}
