package com.superbia.mixin;

import com.superbia.DarkMatterTridentSync;
import com.superbia.ModItems;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 给投掷中的三叉戟加一个“来自人工暗物质三叉戟”的同步标记（普通/服务端也加载）。
 * 只新增一个实体数据字段并在构造/读档时写入，不改动任何原版行为。
 */
@Mixin(ThrownTrident.class)
public abstract class MixinThrownTrident {

    @Inject(method = "defineSynchedData", at = @At("TAIL"), require = 1)
    private void superbia$defineDmFlag(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(DarkMatterTridentSync.IS_ARTIFICIAL_DARK_MATTER, false);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL"), require = 1)
    private void superbia$markDmThrown(Level level, LivingEntity owner, ItemStack stack, CallbackInfo ci) {
        if (stack.is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())) {
            DarkMatterTridentSync.mark((ThrownTrident) (Object) this);
        }
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL"), require = 1)
    private void superbia$markDmThrownAt(Level level, double x, double y, double z, ItemStack stack, CallbackInfo ci) {
        if (stack.is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())) {
            DarkMatterTridentSync.mark((ThrownTrident) (Object) this);
        }
    }

    /** 区块重新加载/读档后 pickupItemStack 来自 NBT，标记需要按物品栈恢复。 */
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"), require = 1)
    private void superbia$restoreDmFlag(ValueInput input, CallbackInfo ci) {
        ThrownTrident self = (ThrownTrident) (Object) this;
        if (self.getWeaponItem().is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())) {
            DarkMatterTridentSync.mark(self);
        }
    }
}
