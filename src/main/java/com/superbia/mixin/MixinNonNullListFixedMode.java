package com.superbia.mixin;

import com.superbia.event.FixedMode;
import com.superbia.event.FixedModeInventoryListOwner;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Best-effort guard for direct NonNullList writes on server player inventory lists. */
@Mixin(NonNullList.class)
public abstract class MixinNonNullListFixedMode implements FixedModeInventoryListOwner {
    @Unique
    private ServerPlayer superbia$fixedModeOwner;
    @Unique
    private int superbia$fixedModeListKind = FixedMode.LIST_NONE;

    @Override
    public void superbia$bindFixedModeOwner(ServerPlayer player, int kind) {
        this.superbia$fixedModeOwner = player;
        this.superbia$fixedModeListKind = kind;
    }

    @Inject(method = "set(ILjava/lang/Object;)Ljava/lang/Object;", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardRawSet(int index, Object element, CallbackInfoReturnable<Object> cir) {
        ServerPlayer owner = this.superbia$fixedModeOwner;
        if (owner != null && FixedMode.blocksRawListWrite(owner, this.superbia$fixedModeListKind, index, element)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "remove(I)Ljava/lang/Object;", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardRawRemove(int index, CallbackInfoReturnable<Object> cir) {
        ServerPlayer owner = this.superbia$fixedModeOwner;
        if (owner != null && FixedMode.blocksRawListRemoval(owner, this.superbia$fixedModeListKind, index)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "add(ILjava/lang/Object;)V", at = @At("HEAD"), cancellable = true)
    private void superbia$fixedModeGuardRawAdd(int index, Object element, CallbackInfo ci) {
        ServerPlayer owner = this.superbia$fixedModeOwner;
        if (owner != null && FixedMode.blocksRawListInsertion(owner, this.superbia$fixedModeListKind, index)) {
            ci.cancel();
        }
    }
}
