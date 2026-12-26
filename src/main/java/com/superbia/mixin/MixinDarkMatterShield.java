package com.superbia.mixin;

import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Target 26 shields are data-driven through BLOCKS_ATTACKS. DarkMatterShieldItem registers
 * zero block delay, 180-degree/full damage reduction and vanilla bypasses_shield tags.
 * The remaining vanilla early return for piercing arrows is opt-out only for the dark shield;
 * all other shields retain vanilla piercing behavior.
 */
@Mixin(LivingEntity.class)
public abstract class MixinDarkMatterShield {
    @Redirect(
            method = "applyItemBlocking(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)F",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;getPierceLevel()B"),
            require = 1)
    private byte superbia$ignorePierceForDarkMatterShield(AbstractArrow arrow) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isUsingItem()) {
            var using = self.getUseItem();
            if (using.getItem() instanceof DarkMatterShieldItem) {
                return 0;
            }
        }
        return arrow.getPierceLevel();
    }
}
