package com.superbia.mixin;

import com.superbia.ModItems;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Advanced undying totem: any hand or player inventory slot may save the entity.
 * Target 26 vanilla checks only hands and uses a data-driven DeathProtection that clears every
 * effect; this preserves the upstream full-inventory lookup, V/V absorption+regeneration and
 * fire resistance, while clearing harmful effects only.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityTotem {
    private static final int EFFECT_DURATION_TICKS = 100;
    private static final int FIRE_RESISTANCE_DURATION_TICKS = 600;
    private static final int EFFECT_AMPLIFIER = 4;

    @Inject(method = "checkTotemDeathProtection(Lnet/minecraft/world/damagesource/DamageSource;)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void superbia$tryAdvancedUndyingTotem(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        ItemStack totem = findAdvancedTotem(self);
        if (totem == null) {
            return;
        }
        InteractionHand hand = handOf(self, totem);
        if (!CommonHooks.onLivingUseTotem(self, source, totem, hand)) {
            return;
        }
        ItemStack used = totem.copy();
        totem.shrink(1);
        if (self instanceof ServerPlayer serverPlayer) {
            serverPlayer.awardStat(Stats.ITEM_USED.get(ModItems.ADVANCED_UNDYING_TOTEM.get()), 1);
            CriteriaTriggers.USED_TOTEM.trigger(serverPlayer, used);
            self.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
        }
        self.setHealth(1.0F);
        // Target removed NeoForge EffectCures.PROTECTED_BY_TOTEM and now vanilla clears all effects.
        // Preserve upstream totem-protection semantics by removing harmful effects and keeping buffs.
        for (MobEffectInstance active : java.util.List.copyOf(self.getActiveEffects())) {
            if (active.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                self.removeEffect(active.getEffect());
            }
        }
        self.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, EFFECT_DURATION_TICKS, EFFECT_AMPLIFIER));
        self.addEffect(new MobEffectInstance(MobEffects.REGENERATION, EFFECT_DURATION_TICKS, EFFECT_AMPLIFIER));
        self.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, FIRE_RESISTANCE_DURATION_TICKS, 0));
        if (self instanceof ServerPlayer serverPlayer) {
            com.superbia.AdvancedTotemFlashPayload.send(serverPlayer);
        }
        self.level().broadcastEntityEvent(self, (byte) 35);
        cir.setReturnValue(true);
    }

    private static ItemStack findAdvancedTotem(LivingEntity entity) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = entity.getItemInHand(hand);
            if (isAdvancedTotem(stack)) {
                return stack;
            }
        }
        if (entity instanceof Player player) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (isAdvancedTotem(stack)) {
                    return stack;
                }
            }
        }
        return null;
    }

    private static boolean isAdvancedTotem(ItemStack stack) {
        return stack.is(ModItems.ADVANCED_UNDYING_TOTEM.get());
    }

    private static InteractionHand handOf(LivingEntity entity, ItemStack stack) {
        if (stack == entity.getMainHandItem()) {
            return InteractionHand.MAIN_HAND;
        }
        if (stack == entity.getItemInHand(InteractionHand.OFF_HAND)) {
            return InteractionHand.OFF_HAND;
        }
        return InteractionHand.MAIN_HAND;
    }
}
