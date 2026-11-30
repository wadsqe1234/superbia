package com.superbia.mixin;

import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 堵住事件层唯一够不到的缺口：**实体移除**（`remove(KILLED)` / `discard()`）。
 *
 * <h2>为什么事件层拦不住</h2>
 * {@code Entity#setRemoved(RemovalReason)} 不经过 {@code die()}，因此**不会 post {@code LivingDeathEvent}**，
 * 也不触发任何可取消事件。典型来源：
 * <ul>
 *   <li>原版 `tickDeath()`：血量 ≤ 0 且没走 `die()` 时，20 tick 后直接 `remove(KILLED)`；</li>
 *   <li>TheTitansNeo `MobEffectDeath`：`hurt(fellOutOfWorld)` + 强推 `deathTime` + `remove(KILLED)`；</li>
 *   <li>`EntityWitherzilla#doLightningAttackTo` 对"高个 / 无敌标记"目标调用 `discard()`。</li>
 * </ul>
 *
 * <h2>为什么只拦两种原因</h2>
 * `setRemoved` 是所有移除路径的公共出口，原版自己就用它做：
 * <ul>
 *   <li>`UNLOADED_TO_CHUNK` —— 区块卸载（拦了会内存泄漏/复制）；</li>
 *   <li>`CHANGED_DIMENSION` —— 换维度、重生（拦了会卡传送）；</li>
 *   <li>`UNLOADED_WITH_PLAYER` —— 玩家下线（拦了会卡退出）。</li>
 * </ul>
 * 所以这里**只拦 `KILLED` / `DISCARDED`**，其余一律原样放行。
 *
 * <h2>安全性</h2>
 * <ul>
 *   <li>只对**我方受保护玩家**生效（{@code isGuarded}）；</li>
 *   <li>破甲窗口内 {@code isGuarded} 返回 false → 傲慢之剑的击杀照常完成；</li>
 *   <li>注入用 {@code require = 0}：万一将来的映射或其它模组改动了这个方法，**降级为不生效**而不是启动崩溃。</li>
 * </ul>
 */
@Mixin(Entity.class)
public abstract class EntityRemovalMixin {

    @Inject(method = "setRemoved", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$blockFatalRemoval(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason != Entity.RemovalReason.KILLED && reason != Entity.RemovalReason.DISCARDED) {
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player player)) {
            return;
        }
        if (!SuperbiaSetGuard.isGuarded(player)) {
            return;                 // 未穿齐全套 / 宽限过期 / 破甲窗口内 → 放行
        }
        ci.cancel();
    }
}
