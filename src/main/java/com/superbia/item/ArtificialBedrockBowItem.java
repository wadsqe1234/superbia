package com.superbia.item;

import com.superbia.ModBlocks;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/**
 * 人造基岩弓：**原版弓的 2 倍伤害**（同样受拉弓程度影响），耐久 3 倍（384 × 3 = 1152）。
 *
 * <p>实现方式：复刻 {@code BowItem#releaseUsing} 的流程，只在生成箭时把
 * {@code baseDamage} 乘以 2；力量/冲击/火矢/无限附魔照常生效。</p>
 */
public class ArtificialBedrockBowItem extends BowItem {
    public ArtificialBedrockBowItem(Properties properties) {
        super(properties);
    }

    /** 铁砧修复材料：人造基岩。 */
    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return repairCandidate.is(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get())
                || super.isValidRepairItem(stack, repairCandidate);
    }

    private static int level(ItemStack stack, Player player, net.minecraft.resources.ResourceKey<Enchantment> key) {
        Holder<Enchantment> holder = player.registryAccess().holderOrThrow(key);
        return EnchantmentHelper.getTagEnchantmentLevel(holder, stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            super.releaseUsing(stack, level, entity, timeLeft);
            return;
        }
        boolean infinite = player.getAbilities().instabuild || level(stack, player, Enchantments.INFINITY) > 0;
        ItemStack ammo = player.getProjectile(stack);
        if (ammo.isEmpty() && !infinite) {
            return;
        }
        int charge = this.getUseDuration(stack, player) - timeLeft;
        float power = getPowerForTime(charge);
        if (power < 0.1F) {
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            ItemStack projectile = ammo.isEmpty() ? new ItemStack(Items.ARROW) : ammo;
            Arrow arrow = new Arrow(serverLevel, player, projectile.copyWithCount(1), stack);
            arrow.setBaseDamage(arrow.getBaseDamage() * 2.0);       // ★ 唯一的改动：伤害翻倍

            arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, power * 3.0F, 1.0F);
            if (power >= 1.0F) {
                arrow.setCritArrow(true);
            }
            int powerLevel = level(stack, player, Enchantments.POWER);
            if (powerLevel > 0) {
                arrow.setBaseDamage(arrow.getBaseDamage() + powerLevel * 0.5 + 0.5);
            }
            // 冲击（Punch）由箭自身依据 weapon（stack）的附魔处理，这里无需手动设置
            if (level(stack, player, Enchantments.FLAME) > 0) {
                arrow.setRemainingFireTicks(100);
            }
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
            if (infinite || (projectile.is(Items.ARROW) && ammo.getCount() > 1)) {
                arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            }
            serverLevel.addFreshEntity(arrow);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F,
                1.0F / (level.getRandom().nextFloat() * 0.4F + 1.2F) + power * 0.5F);
        player.awardStat(Stats.ITEM_USED.get(this));
        if (!player.getAbilities().instabuild) {
            if (!infinite) {
                ammo.shrink(1);
                if (ammo.isEmpty()) {
                    player.getInventory().removeItem(ammo);
                }
            }
        }
        player.stopUsingItem();
    }
}
