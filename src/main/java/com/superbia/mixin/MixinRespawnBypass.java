package com.superbia.mixin;

import com.superbia.combat.RawState;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 重生请求的原始血量闸门：
 * <ul>
 *   <li>观测：每次重生请求打一条日志，显示原始血量与 {@code getHealth()} 的取值 ——
 *       原版对 {@code getHealth() > 0} 的重生请求是静默丢弃，没有这行就无法排查卡死；</li>
 *   <li>一致时（原始血量 == {@code getHealth()}）：按原版语义放行或拒绝，不做任何额外动作；</li>
 *   <li>不一致时按原始状态裁决：原始血量 ≤ 0 而读值 > 0 → 按原版同一套流程强制重生
 *       （启动期还原未生效时的兜底）；原始血量 > 0 而读值 ≤ 0 → 忽略重生请求。</li>
 * </ul>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MixinRespawnBypass {
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger("superbia/death");

    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleClientCommand", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$respawnFromRawState(ServerboundClientCommandPacket packet, CallbackInfo ci) {
        if (packet.getAction() != ServerboundClientCommandPacket.Action.PERFORM_RESPAWN) {
            return;
        }
        if (this.player == null || this.player.wonGame) {
            return;
        }
        ServerGamePacketListenerImpl self = (ServerGamePacketListenerImpl) (Object) this;
        // 与原版方法体第一句一致：网络线程上调用时会排队到服务端线程并抛出 RunningOnDifferentThreadException；
        // 真正在服务端线程里执行的那次调用才会往下走。
        PacketUtils.ensureRunningOnSameThread(packet, self, this.player.serverLevel());

        float raw = RawState.health(this.player);
        float patched = this.player.getHealth();
        LOGGER.info("[superbia] PERFORM_RESPAWN {} raw={} patchedGetHealth={} deadOrDying={} removed={}",
                this.player.getGameProfile().getName(), raw, patched,
                this.player.isDeadOrDying(), RawState.removed(this.player));

        if (raw > 0.0F) {
            if (patched <= 0.0F) {
                LOGGER.info("[superbia] ignored respawn request for alive {} raw={} patched={}",
                        this.player.getGameProfile().getName(), raw, patched);
                ci.cancel();                          // 活着：忽略重生请求
            }
            return;                                   // 否则交给原版逻辑
        }
        if (patched <= 0.0F) {
            return;                                   // 原版检查本来就会通过：交给原版逻辑
        }

        // 原始血量 ≤ 0 而 getHealth() > 0 → 按原版流程强制重生
        var server = ((ServerCommonListenerAccessors) (Object) this).superbia$server();
        this.player = server.getPlayerList().respawn(this.player, false, Entity.RemovalReason.KILLED);
        if (server.isHardcore()) {
            this.player.setGameMode(GameType.SPECTATOR);
            this.player.level().getGameRules().getRule(GameRules.RULE_SPECTATORSGENERATECHUNKS)
                    .set(false, server);
        }
        LOGGER.info("[superbia] forced respawn for {} -> raw={} patched={}",
                this.player.getGameProfile().getName(), RawState.health(this.player), this.player.getHealth());
        ci.cancel();
    }
}
