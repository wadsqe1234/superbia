package com.superbia.mixin;

import com.superbia.ModItems;
import com.superbia.client.TotemActivationState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 图腾触发的 HUD 旋转大图标：原本固定是原版不死图腾（ClientPacketListener 的 findTotem 只认
 * Items.TOTEM_OF_UNDYING）。当服务端 {@code AdvancedTotemFlashPayload} 标记了本次触发来自
 * 改良型不死图腾时，把 {@code displayItemActivation} 的参数换成改良型不死图腾的物品栈，
 * 动画其余部分（时长、旋转、音效、粒子）保持原版。
 */
@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {

    @ModifyVariable(method = "displayItemActivation(Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private ItemStack superbia$advancedTotemActivationIcon(ItemStack original) {
        if (TotemActivationState.consumeAdvancedTotem()) {
            return new ItemStack(ModItems.ADVANCED_UNDYING_TOTEM.get());
        }
        return original;
    }
}
