package com.superbia.mixin;

import com.superbia.combat.ForceKillState;
import com.superbia.combat.RawState;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 暂停强杀目标 / 已死玩家的背包 tick（跳过 ItemStack#inventoryTick）。 */
@Mixin(Inventory.class)
public abstract class MixinInventoryTick {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$pauseInventoryTick(CallbackInfo ci) {
        Player p = this.player;
        if (p == null || p.level() == null) {
            return;
        }
        if (p.level().isClientSide()) {
            if (p.isLocalPlayer() && RawState.health(p) <= 0.0F) {
                ci.cancel();
            }
            // 服务端同样暂停一切原始血量 ≤ 0 玩家的背包 tick：血量 ≤ 0 即处于死亡流程，
            // 期间任何物品的每 tick 写入（如回血）都会把死亡状态洗回"活着"，
            // 让原版重生门槛把重生请求静默丢弃。重生换用新实体后血量 > 0，自动恢复 tick。
            // 我方剑命中全套玩家后的交战锁同理：使命中结果先于判定落地，不被每 tick 回血抹掉。
        } else if (ForceKillState.isTracked(p)
                || com.superbia.event.SuperbiaSetGuard.isSwordEngaged(p)
                || RawState.health(p) <= 0.0F) {
            ci.cancel();
        }
    }
}
