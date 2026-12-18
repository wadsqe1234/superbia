package com.superbia.mixin;

import com.superbia.event.AntiDisarm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 标记经由容器槽位发起的写入，供防缴械判断这是玩家的正常界面操作。 */
@Mixin(Slot.class)
public abstract class MixinSlotActionGuard {
    @Inject(method = "set(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void superbia$pushSlotAction(ItemStack stack, CallbackInfo ci) {
        AntiDisarm.pushSlotAction();
    }

    @Inject(method = "set(Lnet/minecraft/world/item/ItemStack;)V", at = @At("RETURN"))
    private void superbia$popSlotAction(ItemStack stack, CallbackInfo ci) {
        AntiDisarm.popSlotAction();
    }
}
