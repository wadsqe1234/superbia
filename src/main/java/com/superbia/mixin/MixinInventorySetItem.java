package com.superbia.mixin;

import com.superbia.event.AntiDisarm;
import com.superbia.event.FixedMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 防缴械的槽位层：拦截与刚被取消的强制缴械掉落物对应的槽位清空写入。
 * 只在短窗口内、且这段时间没有正常转移的情况下生效（判定见 {@link AntiDisarm#shouldBlockClear}）。
 */
@Mixin(Inventory.class)
public abstract class MixinInventorySetItem {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "setItem(ILnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void superbia$guardForcedDisarm(int slot, ItemStack stack, CallbackInfo ci) {
        if (!(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Inventory inventory = (Inventory) (Object) this;
        ItemStack old = inventory.getItem(slot);
        if (FixedMode.blocksReplace(serverPlayer, slot, stack)) {
            ci.cancel();
            return;
        }
        if (AntiDisarm.shouldBlockClear(serverPlayer, old, stack)) {
            ci.cancel();
        }
    }
}
