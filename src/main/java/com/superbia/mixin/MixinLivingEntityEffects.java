package com.superbia.mixin;

import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 穿齐傲慢盔甲时**拒绝一切有害状态效果**（替代原先"每 tick 遍历清除"）。
 *
 * <h2>为什么放在注入层而不是事件层</h2>
 * 事件层只能"先让它加上、再每 tick 清掉"：中间那一 tick 里效果是真实生效的
 * （减速/致盲/凋零会先扣一次血或影响一次移动），而且每 tick 都要遍历效果列表。
 * 在 {@code addEffect} 入口直接拒绝，效果**从未进入**玩家，零延迟、零热路径开销。
 *
 * <h2>细节</h2>
 * <ul>
 *   <li>{@code addEffect(MobEffectInstance)} 是 final 且直接转调两参数版本，
 *       所以只注入两参数版本即可覆盖两种调用；</li>
 *   <li>只拦 {@link MobEffectCategory#HARMFUL}，所以我们自己的隐藏夜视（BENEFICIAL）不受影响；</li>
 *   <li>判据用 {@code isGuarded}：脱甲宽限过期后自动失效，与其它防护层一致；</li>
 *   <li>{@code require = 0}：映射或其它模组变化时降级为不生效，不启动崩溃。</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityEffects {

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$rejectHarmfulEffects(MobEffectInstance effect, Entity source,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (effect == null) {
            return;
        }
        if (effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
            return;
        }
        if (!((Object) this instanceof Player player)) {
            return;
        }
        if (!SuperbiaSetGuard.isGuarded(player)) {
            return;
        }
        cir.setReturnValue(false);
    }
}
