package com.superbia.item;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Artificial dark-matter trident. +26 melee damage, 3x thrown/riptide damage, and riptide may
 * start outside water/rain after the vanilla 10-tick charge.
 */
public class DarkMatterTridentItem extends TridentItem {
    public static final double MELEE_ATTACK_DAMAGE = 26.0D;

    public DarkMatterTridentItem(Properties properties) {
        super(properties);
    }

    /** Same attribute shape as target TridentItem, with melee damage raised from 8 to 26. */
    public static ItemAttributeModifiers createAttributes() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, MELEE_ATTACK_DAMAGE,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.9F,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.nextDamageWillBreak()) {
            return InteractionResult.FAIL;
        }
        // Upstream removable restriction: vanilla also fails for riptide outside water/rain.
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        int used = this.getUseDuration(stack, entity) - timeLeft;
        if (used < 10) {
            return false;
        }
        float spinStrength = EnchantmentHelper.getTridentSpinAttackStrength(stack, player);
        // Upstream removable restriction again: no isInWaterOrRain/passenger gate for riptide.
        if (stack.nextDamageWillBreak()) {
            return false;
        }
        Holder<SoundEvent> sound = EnchantmentHelper.pickHighestLevel(stack, EnchantmentEffectComponents.TRIDENT_SOUND)
                .orElse(SoundEvents.TRIDENT_THROW);
        player.awardStat(Stats.ITEM_USED.get(this));
        if (level instanceof ServerLevel serverLevel) {
            stack.hurtWithoutBreaking(1, player);
            if (spinStrength == 0.0F) {
                ItemStack thrownItemStack = stack.consumeAndReturn(1, player);
                ThrownTrident trident = Projectile.spawnProjectileFromRotation(
                        ThrownTrident::new, serverLevel, thrownItemStack, player, 0.0F, 2.5F, 1.0F);
                if (player.hasInfiniteMaterials()) {
                    trident.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                }
                level.playSound(null, trident, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                return true;
            }
        }
        if (spinStrength > 0.0F) {
            float yaw = player.getYRot();
            float pitch = player.getXRot();
            float dirX = -Mth.sin(yaw * (float) (Math.PI / 180.0)) * Mth.cos(pitch * (float) (Math.PI / 180.0));
            float dirY = -Mth.sin(pitch * (float) (Math.PI / 180.0));
            float dirZ = Mth.cos(yaw * (float) (Math.PI / 180.0)) * Mth.cos(pitch * (float) (Math.PI / 180.0));
            float len = Mth.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
            dirX *= spinStrength / len;
            dirY *= spinStrength / len;
            dirZ *= spinStrength / len;
            player.push(dirX, dirY, dirZ);
            // Vanilla riptide hit damage 8.0 -> 24.0 for artificial dark matter.
            player.startAutoSpinAttack(20, TridentItem.BASE_DAMAGE * 3.0F, stack);
            if (player.onGround()) {
                player.move(MoverType.SELF, new Vec3(0.0, 1.1999999F, 0.0));
            }
            level.playSound(null, player, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            return true;
        }
        return false;
    }
}
