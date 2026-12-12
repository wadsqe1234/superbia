package com.superbia.mixin;

import com.superbia.combat.VetoOverride;
import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 守护层的**方法级出口**：在 {@code die()} 的第一行就把受保护玩家的死亡拦下。
 *
 * <h2>为什么光靠事件层不够</h2>
 * 现有死亡否决挂在 {@code LivingDeathEvent} 上，而该事件是在 {@code die()} **内部**发出的：
 * <ol>
 *   <li>某些攻击会直接改写这个事件调用的返回值，事件层的否决等于没发生；</li>
 *   <li>只要 {@code die()} 跑过事件那一行，服务端就会进入"已死亡"状态，
 *       并给客户端发送死亡界面包——此后即使血量被修回来，
 *       玩家也会卡在"界面显示已死、实际没死、点重生没反应"的割裂态；</li>
 *   <li>事件监听之间还依赖注册顺序，顺序变化就可能漏掉否决。</li>
 * </ol>
 * 在 {@code die()} 的 HEAD 取消，上述情况全部不会发生：死亡界面包、掉落、统计、
 * 死亡标记都不会产生，连事件本身都不会发出。
 *
 * <p>之所以两个类都要注入：{@code ServerPlayer#die} 是独立实现（不调用 {@code super.die}），
 * 它自己负责发死亡界面包与掉落；只拦 {@link LivingEntity#die} 对玩家无效。</p>
 *
 * <h2>放行条件（任何一个成立就不拦）</h2>
 * <ul>
 *   <li>不是玩家；</li>
 *   <li>未受保护（未穿齐 / 卸甲宽限过期 / 处于破甲窗口）——自家剑的击杀走的就是这条；</li>
 *   <li>我方强制击杀正在处理该目标（{@link VetoOverride} 的待处理集合）；</li>
 *   <li>该玩家的死亡已经提交过（正在走原版死亡流程，不能半路截断）。</li>
 * </ul>
 *
 * <p>{@code require = 0}：映射变动时降级为"这一层不生效"，由事件层继续兜底，而不是启动崩溃。</p>
 */
@Mixin({LivingEntity.class, ServerPlayer.class})
public abstract class MixinDieGuard {

    @Inject(method = "die", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$vetoDie(DamageSource source, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player player)) {
            return;
        }
        if (self.level().isClientSide()) {
            return;                              // 只管服务端：客户端死亡动画照原版走
        }
        boolean committed = SuperbiaSetGuard.isDeathCommitted(player);
        if (committed) {
            return;                              // 已在死亡流程里，放行
        }
        if (!SuperbiaSetGuard.isGuarded(player)) {
            return;                              // 破甲窗口 / 卸甲宽限过期 / 未穿齐 → 正常死亡
        }
        if (VetoOverride.isPending(player)) {
            return;                              // 我方剑发起的强制击杀 → 放行
        }
        ci.cancel();
        player.deathTime = 0;
        player.setHealth(SuperbiaSetGuard.repairTarget(player));
        // 诊断用：默认静默，需要排查时把 com.superbia 日志级别调到 DEBUG
        org.slf4j.LoggerFactory.getLogger("superbia/dieguard")
                .debug("[dieguard] 方法层拦下死亡: {} ({})", player.getGameProfile().getName(), source.getMsgId());
    }
}
