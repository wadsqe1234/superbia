package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.21.1 vanilla {@code Wolf} hardcodes {@link Items#WOLF_ARMOR} in two places:
 * <ul>
 *   <li>{@code hasArmor()} decides whether armor renders and absorbs damage;</li>
 *   <li>{@code mobInteract()} decides whether a tamed wolf accepts armor from the player's hand.</li>
 * </ul>
 * Both checks are extended to accept our custom wolf armors: Artificial Bedrock Wolf Armor and
 * Stellar Hunter Wolf Armor. Everything else in the vanilla wolf armor pipeline (BODY slot,
 * attributes, cracking, shears removal, drops) already works through {@code AnimalArmorItem} with
 * {@code BodyType.CANINE}.
 */
@Mixin(Wolf.class)
public abstract class MixinWolfArtificialBedrockArmor {

    @Inject(method = "hasArmor", at = @At("HEAD"), cancellable = true)
    private void superbia$recognizeArtificialBedrockWolfArmor(CallbackInfoReturnable<Boolean> cir) {
        Wolf self = (Wolf) (Object) this;
        if (isCustomWolfArmor(self.getBodyArmorItem())) {
            cir.setReturnValue(true);
        }
    }

    /**
     * First {@code ItemStack.is(Item)} call in {@code mobInteract} is the vanilla wolf-armor
     * equip check. Later bone checks in the same method are untouched.
     */
    @Redirect(
            method = "mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z",
                    ordinal = 0))
    private boolean superbia$acceptArtificialBedrockWolfArmor(ItemStack stack, Item item) {
        return stack.is(item)
                || (item == Items.WOLF_ARMOR && isCustomWolfArmor(stack));
    }

    private static boolean isCustomWolfArmor(ItemStack stack) {
        return stack.is(ModItems.ARTIFICIAL_BEDROCK_WOLF_ARMOR.get())
                || stack.is(ModItems.SUPERBIA_WOLF_ARMOR.get());
    }
}
