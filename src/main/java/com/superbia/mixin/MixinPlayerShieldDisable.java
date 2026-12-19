package com.superbia.mixin;

import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 暗物质能量护盾不会被破盾：原版 {@code Player#blockUsingShield} 在攻击者
 * {@code canDisableShield()} 为 true 时会调用 {@code disableShield()}（斧、监守者等）。
 * 玩家正在用暗物质能量护盾格挡时，把这个判断结果改为 false；原有的击退反制仍然保留。
 */
@Mixin(Player.class)
public abstract class MixinPlayerShieldDisable {

    @Redirect(method = "blockUsingShield(Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;canDisableShield()Z"))
    private boolean superbia$preventDarkMatterShieldDisable(LivingEntity attacker) {
        Player self = (Player) (Object) this;
        if (self.isUsingItem() && self.getUseItem().getItem() instanceof DarkMatterShieldItem) {
            return false;
        }
        return attacker.canDisableShield();
    }
}
