package com.superbia.mixin;

import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 暗物质能量护盾的格挡规则。
 *
 * <p>原版 {@code LivingEntity#isBlocking()} 要求使用时间 ≥ 5 tick 才生效；这里对暗物质能量护盾
 * 提前返回 true（只要正在使用且物品能执行 SHIELD_BLOCK 动作），从而举起瞬间就能格挡。</p>
 *
 * <p>原版 {@code LivingEntity#isDamageSourceBlocked(DamageSource)} 会检查穿透等级并计算正面朝向；
 * 对暗物质能量护盾直接走专属分支：不检查来源方向、不检查穿透，只保留原版
 * {@code bypasses_shield} 伤害类型标签（/kill、虚空、落石等仍按原版规则无视盾牌）。</p>
 */
@Mixin(LivingEntity.class)
public abstract class MixinDarkMatterShield {

    @Inject(method = "isBlocking", at = @At("HEAD"), cancellable = true)
    private void superbia$instantDarkMatterShieldBlock(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.isUsingItem()) {
            return;
        }
        ItemStack using = self.getUseItem();
        if (using.getItem() instanceof DarkMatterShieldItem
                && using.canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isDamageSourceBlocked", at = @At("HEAD"), cancellable = true)
    private void superbia$omnidirectionalDarkMatterShield(DamageSource source,
                                                          CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.isUsingItem()) {
            return;
        }
        ItemStack using = self.getUseItem();
        if (!(using.getItem() instanceof DarkMatterShieldItem)
                || !using.canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
            return;
        }
        // 全方位格挡；但仍尊重原版的 bypasses_shield（如 /kill、虚空、落铁砧/钟乳石等）。
        cir.setReturnValue(!source.is(DamageTypeTags.BYPASSES_SHIELD));
    }
}
