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
 * 傲慢护腿（单件）：不会被任何流体减速。
 *
 * <h2>原版在哪儿减速</h2>
 * {@code LivingEntity#travel} 的流体分支把移动输入从陆地的 {@code getSpeed()}（0.6 摩擦时
 * 恰好为 getSpeed()）压到 {@code f5 = 0.02}，水平阻力也从 {@code 0.6 × 0.91 = 0.546}
 * 变成水里的 {@code 0.8}（疾跑 0.9、海豚的恩惠 0.96）和熔岩的 {@code 0.5}。
 * 稳态速度 = 输入 / (1 − 阻力)：陆地 0.1 / 0.454 ≈ 0.22 格/tic，水里 0.02 / 0.2 = 0.1，
 * 熔岩 0.02 / 0.5 = 0.04。
 *
 * <h2>这里怎么改</h2>
 * 穿傲慢护腿时：
 * <ul>
 *   <li>水 / 任意非熔岩流体分支（含 NeoForge 的 {@code isInFluidType} 分支）：
 *       把 {@code moveRelative} 的输入换成 {@code getSpeed()}，把水平阻力换成 0.546；</li>
 *   <li>熔岩分支：同上，浅熔岩的 {@code multiply(0.5, 0.8, 0.5)} 与深熔岩的
 *       {@code scale(0.5)} 只把水平 0.5 换成 0.546，垂直分量（0.8 / 0.5）照旧；</li>
 *   <li>有海豚的恩惠时不接管（原版 0.96 已经比陆地还快，别反而改慢）。</li>
 * </ul>
 * 垂直方向的浮力、下沉、{@code getFluidFallingAdjustedMovement} 全部保持原版；
 * 流动流体推人的 {@code isPushedByFluid} 是另一件事，也不动。
 *
 * <p>{@code require = 0}：注入失败时降级为原版表现。</p>
 */
@Mixin(LivingEntity.class)
public abstract class MixinFluidSlowdown {

    /** 陆地行走的水平阻力：默认方块摩擦 0.6 × 0.91。 */
    private static final float SUPERBIA$LAND_DRAG = 0.546F;

    private boolean superbia$hasSuperbiaLeggings() {
        return (Object) this instanceof Player player
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get());
    }

    /** 水/其它流体分支：海豚的恩惠在场时不接管（它本身更快）。 */
    private boolean superbia$ignoreWaterSlowdown() {
        return superbia$hasSuperbiaLeggings()
                && !((LivingEntity) (Object) this).hasEffect(MobEffects.DOLPHINS_GRACE);
    }

    // ------------------------------------------------------------ 水/其它流体分支

    @Redirect(method = "travel(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V",
                    ordinal = 0),
            require = 0)
    private void superbia$waterInput(LivingEntity self, float amount, Vec3 vec) {
        self.moveRelative(superbia$ignoreWaterSlowdown() ? self.getSpeed() : amount, vec);
    }

    @Redirect(method = "travel(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 0),
            require = 0)
    private Vec3 superbia$waterDrag(Vec3 vec, double x, double y, double z) {
        if (superbia$ignoreWaterSlowdown()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, y, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.multiply(x, y, z);
    }

    // ------------------------------------------------------------ 熔岩分支

    @Redirect(method = "travel(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V",
                    ordinal = 1),
            require = 0)
    private void superbia$lavaInput(LivingEntity self, float amount, Vec3 vec) {
        self.moveRelative(superbia$hasSuperbiaLeggings() ? self.getSpeed() : amount, vec);
    }

    @Redirect(method = "travel(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 1),
            require = 0)
    private Vec3 superbia$lavaDrag(Vec3 vec, double x, double y, double z) {
        if (superbia$hasSuperbiaLeggings()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, y, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.multiply(x, y, z);
    }

    /** 深熔岩的 {@code scale(0.5)}：水平换 0.546，垂直保持 0.5。 */
    @Redirect(method = "travel(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 0),
            require = 0)
    private Vec3 superbia$lavaDeepDrag(Vec3 vec, double factor) {
        if (superbia$hasSuperbiaLeggings()) {
            return vec.multiply((double) SUPERBIA$LAND_DRAG, factor, (double) SUPERBIA$LAND_DRAG);
        }
        return vec.scale(factor);
    }
}
