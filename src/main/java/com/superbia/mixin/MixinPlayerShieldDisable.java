package com.superbia.mixin;

import com.superbia.item.DarkMatterShieldItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Target 26 applies shield disabling through the BLOCKS_ATTACKS component. The dark-matter
 * shield opts out of that disable call only; vanilla knockback in super.blockUsingItem remains.
 */
@Mixin(Player.class)
public abstract class MixinPlayerShieldDisable {
    @Redirect(
            method = "blockUsingItem(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/component/BlocksAttacks;disable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void superbia$preventDarkMatterShieldDisable(BlocksAttacks blocksAttacks, ServerLevel level,
                                                         LivingEntity defender, float seconds, ItemStack blockingItem) {
        Player self = (Player) (Object) this;
        if (blockingItem != null && blockingItem.getItem() instanceof DarkMatterShieldItem) {
            return;
        }
        blocksAttacks.disable(level, defender, seconds, blockingItem);
    }
}
