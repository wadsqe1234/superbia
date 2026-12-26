package com.superbia.mixin;

import com.superbia.item.DarkMatterCrossbowItem;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 暗物质强化弩在铁砧上无视多重射击与穿透的互斥：
 * 原版 {@code AnvilMenu#createResult} 用 {@code Enchantment.areCompatible(holder, existing)} 判断能否叠加附魔。
 * 当目标物品是暗物质强化弩且冲突双方正好是（多重射击、穿透）时改为兼容；其它物品与其它附魔组合完全照旧。
 */
@Mixin(AnvilMenu.class)
public abstract class MixinAnvilMenuDarkCrossbow {

    // Target 26 split createResult (final wrapper) from createResultInternal, where enchantment
    // compatibility is now evaluated directly against Enchantment.areCompatible(Holder,Holder).
    @Redirect(method = "createResultInternal",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/Enchantment;areCompatible(Lnet/minecraft/core/Holder;Lnet/minecraft/core/Holder;)Z"))
    private boolean superbia$allowMultishotPiercingOnDarkCrossbow(Holder<Enchantment> first, Holder<Enchantment> second) {
        if (Enchantment.areCompatible(first, second)) {
            return true;
        }
        AnvilMenu self = (AnvilMenu) (Object) this;
        ItemStack target = self.getSlot(0).getItem();
        return target.getItem() instanceof DarkMatterCrossbowItem
                && DarkMatterCrossbowItem.isMultishotPiercingPair(first, second);
    }
}
