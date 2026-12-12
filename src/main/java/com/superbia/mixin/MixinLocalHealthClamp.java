package com.superbia.mixin;

import com.superbia.combat.VetoOverride;
import com.superbia.event.SuperbiaSetGuard;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 血量写入的两道闸门。
 *
 * <h2>服务端：不让受保护玩家出现 0 血量（从源头消除）</h2>
 * <p>把"必杀"写在物品挥砍回调里的攻击，被免伤层挡下后通常改成直接 {@code setHealth(0)}。
 * 血量是同步数据项（{@code LivingEntity.DATA_HEALTH_ID}），服务端一旦把它写成 0，
 * 实体追踪就会把 {@code health=0} **以实体数据包**发给客户端；客户端通过
 * {@code SynchedEntityData} 直接落值，**不经过 {@code setHealth}**。
 * 于是客户端血量变成 0、{@code isDeadOrDying()} 为真，而原版在
 * {@code Minecraft#setScreen(null)} 里有一条兜底会把界面换成 {@code DeathScreen(null)}
 * （没有死亡信息）；服务端其实没死、血量也早已修回，但那个界面不会自己关，
 * 重生请求又因为服务端血量 > 0 被丢弃 —— 玩家卡在"显示已死、实际没死、点重生没反应"。</p>
 *
 * <p>因此在**写入的同一瞬间**就把 ≤0 改成修复目标，服务端从来不存在 0 血量，
 * 也就没有任何可同步的 0。破甲窗口内 {@code isGuarded} 为 false，自家剑的击杀照常落地。</p>
 *
 * <h2>客户端：兜住其它代码对本地玩家的 0 血量直写</h2>
 * <p>有些攻击的挥砍回调**客户端也会执行**（挥砍动画要在每个客户端回放），
 * 同一段 {@code setHealth(0)} 会对本地玩家再跑一次。服务端血量包作用域内一律放行
 * （服务端是权威，真死亡不能被掩盖）。</p>
 *
 * <p>{@code require = 0}：注入失败时降级为原版表现。</p>
 */
@Mixin(LivingEntity.class)
public abstract class MixinLocalHealthClamp {

    @Inject(method = "setHealth", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$clampZeroWrite(float health, CallbackInfo ci) {
        if (health > 0.0F) {
            return;
        }
        Object self = (Object) this;
        if (!(self instanceof Player player)) {
            return;
        }
        // 判据必须用实体所在的那一侧，不能用 FMLEnvironment.dist：
        // 集成服（局域网）里整个进程都是 CLIENT，dist 判不出"这段代码跑在服务端线程上"。
        if (player.level() == null) {
            return;
        }
        boolean serverSide = !player.level().isClientSide();

        if (serverSide) {
            // ---- 服务端：受保护玩家的 ≤0 写入就地改成修复目标 ----
            if (!SuperbiaSetGuard.isGuarded(player)) {
                return;                        // 破甲窗口 / 卸甲宽限过期 / 未穿齐 → 正常死亡
            }
            if (VetoOverride.isPending(player)) {
                return;                        // 我方强制击杀
            }
            if (SuperbiaSetGuard.isDeathCommitted(player)) {
                return;                        // 已在死亡流程里
            }
            float target = SuperbiaSetGuard.repairTarget(player);
            if (target <= 0.0F) {
                return;                        // 修复目标本身为 0（缺口吃满）→ 交给死亡流程
            }
            ci.cancel();
            player.setHealth(target);
            return;
        }

        // ---- 客户端：本地玩家穿齐甲时的 0 血量直写 ----
        if (!com.superbia.client.ClientHealthGuard.shouldClamp(player)) {
            return;
        }
        ci.cancel();
    }
}
