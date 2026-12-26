package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Superbia leggings: ignore fluid movement slowdown.
 *
 * <p>26.1.2 moved the old inline fluid branches of {@code travel} into dedicated
 * {@code travelInWater}/{@code travelInLava} methods. The five redirects retarget those methods
 * directly. Water and lava inputs become {@code getSpeed()}, horizontal drag becomes the
 * land value 0.546, while vertical lava components remain vanilla. Dolphin's Grace keeps its
 * faster vanilla water handling. Injection failures stay loud ({@code require = 1}).</p>
 */
@Mixin(LivingEntity.class)
public abstract class MixinFluidSlowdown {
    private static final float SUPERBIA$LAND_DRAG = 0.546F;

    private boolean superbia$hasSuperbiaLeggings() {
        return (Object) this instanceof Player player
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get());
    }

    private boolean superbia$ignoreWaterSlowdown() {
        return superbia$hasSuperbiaLeggings()
                && !((LivingEntity) (Object) this).hasEffect(MobEffects.DOLPHINS_GRACE);
    }

    @Redirect(method = "travelInWater(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"),
            require = 1)
    private void superbia$waterInput(LivingEntity self, float amount, Vec3 vec) {
        self.moveRelative(superbia$ignoreWaterSlowdown() ? self.getSpeed() : amount, vec);
    }

    @Redirect(method = "travelInWater(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"),
            require = 1)
    private Vec3 superbia$waterDrag(Vec3 vec, double x, double y, double z) {
        if (superbia$ignoreWaterSlowdown()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, y, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.multiply(x, y, z);
    }

    @Redirect(method = "travelInLava(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"),
            require = 1)
    private void superbia$lavaInput(LivingEntity self, float amount, Vec3 vec) {
        self.moveRelative(superbia$hasSuperbiaLeggings() ? self.getSpeed() : amount, vec);
    }

    /** Shallow lava: replace only horizontal 0.5, keep vertical 0.8. */
    @Redirect(method = "travelInLava(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"),
            require = 1)
    private Vec3 superbia$lavaDrag(Vec3 vec, double x, double y, double z) {
        if (superbia$hasSuperbiaLeggings()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, y, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.multiply(x, y, z);
    }

    /** Deep lava: replace only horizontal factor, keep vertical 0.5. */
    @Redirect(method = "travelInLava(Lnet/minecraft/world/phys/Vec3;DZD)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"),
            require = 1)
    private Vec3 superbia$lavaDeepDrag(Vec3 vec, double factor) {
        if (superbia$hasSuperbiaLeggings()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, factor, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.scale(factor);
    }
}
