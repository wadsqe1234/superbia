package com.superbia.mixin;

import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.server.level.ServerLevel;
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
 *   <li>部分自定义 Boss 在效果结束时直接移除实体。</li>
 *   <li>个别实现会在特殊攻击中直接 {@code discard()} 目标。</li>
 * </ul>
 *
 * <h2>为什么只拦两种原因</h2>
 * `setRemoved` / `remove` / `discard` 都会落到 `KILLED` / `DISCARDED` 或正常生命周期原因；原版自己用：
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
 *   <li>注入用 {@code require = 0}：万一将来的映射或实现改动了这些方法，**降级为不生效**而不是启动崩溃；</li>
 *   <li>`remove` / `discard` 是同类入口的额外兜底；绕过这些方法的反射摘除由
 *       {@code GuardDetachWatchdog} 负责恢复。</li>
 * </ul>
 */
@Mixin(Entity.class)
public abstract class EntityRemovalMixin {

    @Inject(method = "setRemoved", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$blockFatalRemoval(Entity.RemovalReason reason, CallbackInfo ci) {
        if (superbia$shouldBlock((Entity) (Object) this, reason)) {
            ci.cancel();
        }
    }

    @Inject(method = "remove", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$blockFatalRemove(Entity.RemovalReason reason, CallbackInfo ci) {
        if (superbia$shouldBlock((Entity) (Object) this, reason)) {
            ci.cancel();
        }
    }

    @Inject(method = "discard", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$blockFatalDiscard(CallbackInfo ci) {
        if (superbia$shouldBlock((Entity) (Object) this, Entity.RemovalReason.DISCARDED)) {
            ci.cancel();
        }
    }

    private static boolean superbia$shouldBlock(Entity self, Entity.RemovalReason reason) {
        if (reason != Entity.RemovalReason.KILLED && reason != Entity.RemovalReason.DISCARDED) {
            return false;
        }
        if (!(self instanceof Player player)) {
            return false;
        }
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        var server = serverLevel.getServer();
        if (server == null) {
            return false;
        }
        // 重生/登出流程会先把玩家移出在线列表，再移除旧实体。
        // 此时这个实例已经不是"在线玩家"，必须放行：
        // 否则旧实体会留在世界里，而新玩家会复用同一个实体 id，
        // 其它客户端不会为已存在的 id 重新生成实体 → 表现为复活后对别人隐形。
        // 注意用在线列表判定：重生流程先移除 players、稍后才更新 UUID 索引，
        // 用 UUID 查会仍然命中旧实例，判不出来。
        if (!server.getPlayerList().getPlayers().contains(player)) {
            return false;
        }
        if (SuperbiaSetGuard.isDeathCommitted(player)) {
            return false;                 // 死亡已经提交 → 放行：重生流程需要把旧玩家实体移除
        }
        if (!SuperbiaSetGuard.isGuarded(player)) {
            return false;                 // 未穿齐全套 / 宽限过期 / 破甲窗口内 → 放行
        }
        return true;
    }
}
