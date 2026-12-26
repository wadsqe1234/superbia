package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 暗物质强化三叉戟的投掷伤害 ×3。
 *
 * <p>原版 {@code ThrownTrident.onHitEntity} 把基础伤害写死为 {@code float f = 8.0F}，
 * 然后调用 {@code EnchantmentHelper.modifyDamage(serverlevel, getWeaponItem(), target, source, f)}
 * 让穿刺等附魔在其中加成。这里重定向这次调用：当投掷物记录的武器栈是暗物质强化三叉戟时，
 * 把传入的 8.0F 改为 24.0F，再交给原版附魔修改逻辑，因此附魔加成仍与原版一样叠加在基础伤害之上。</p>
 */
@Mixin(ThrownTrident.class)
public abstract class MixinThrownTridentDamage {

    @Redirect(method = "onHitEntity(Lnet/minecraft/world/phys/EntityHitResult;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;"
                            + "modifyDamage(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;"
                            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float superbia$tripleDarkMatterTridentDamage(ServerLevel level, ItemStack weapon, Entity target,
                                                          DamageSource source, float damage) {
        float base = weapon.is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get()) ? damage * 3.0F : damage;
        return EnchantmentHelper.modifyDamage(level, weapon, target, source, base);
    }
}
