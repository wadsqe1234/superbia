package com.superbia.mixin;

import com.superbia.event.FixedMode;
import com.superbia.event.FixedModeInventoryListOwner;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Early, server-authoritative guards for fixed-mode hotbar and armour slots. */
@Mixin(Inventory.class)
public abstract class MixinInventoryFixedMode {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "<init>(Lnet/minecraft/world/entity/player/Player;)V", at = @At("RETURN"))
    private void superbia$fixedModeBindInventoryLists(Player owner, CallbackInfo ci) {
        if (owner instanceof ServerPlayer serverPlayer) {
            Inventory inventory = (Inventory) (Object) this;
            ((FixedModeInventoryListOwner) (Object) inventory.items)
                    .superbia$bindFixedModeOwner(serverPlayer, FixedMode.LIST_ITEMS);
            ((FixedModeInventoryListOwner) (Object) inventory.armor)
                    .superbia$bindFixedModeOwner(serverPlayer, FixedMode.LIST_ARMOR);
            ((FixedModeInventoryListOwner) (Object) inventory.offhand)
                    .superbia$bindFixedModeOwner(serverPlayer, FixedMode.LIST_OFFHAND);
        }
    }

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockAdd(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        // Covers reference-passing mods that hand a live equipped stack to Player#addItem.
        if (FixedMode.blocksLiveStack(this.player, stack)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "removeItem(II)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockRemove(int slot, int amount, CallbackInfoReturnable<ItemStack> cir) {
        if (FixedMode.blocksRemoval(this.player, slot)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "removeItem(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockRemoveReference(ItemStack stack, CallbackInfo ci) {
        if (FixedMode.blocksLiveStack(this.player, stack)) {
            ci.cancel();
        }
    }

    @Inject(method = "removeItemNoUpdate(I)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockRemoveNoUpdate(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (FixedMode.blocksRemoval(this.player, slot)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "dropAll()V", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockDropAll(CallbackInfo ci) {
        if (this.player instanceof ServerPlayer serverPlayer && FixedMode.hasAnyLockedSlot(serverPlayer)
                && !FixedMode.isDeathDropAllowed(serverPlayer)) {
            ci.cancel();
        }
    }

    @Inject(method = "clearContent()V", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeBlockClearContent(CallbackInfo ci) {
        if (this.player instanceof ServerPlayer serverPlayer && FixedMode.hasAnyLockedSlot(serverPlayer)
                && !FixedMode.isDeathDropAllowed(serverPlayer)) {
            ci.cancel();
        }
    }

}
