package com.superbia.item;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 暗物质强化三叉戟。
 *
 * <ul>
 *   <li><b>近战攻击</b>：攻击力修饰符 +26（玩家基础 1 → 面板 27），攻击速度保持原版三叉戟的 -2.9；
 *       其余属性、耐久、附魔、引雷/忠诚/穿刺等照旧。</li>
 *   <li><b>投掷伤害</b>：投出的 {@code ThrownTrident} 基础伤害 8.0 → 24.0（×3），见
 *       {@code MixinThrownTridentDamage}；穿刺等附魔加成仍按原版在基础伤害之上结算。</li>
 *   <li><b>激流</b>：{@link #use} 与 {@link #releaseUsing} 复刻原版三叉戟流程，但对暗物质强化三叉戟
 *       移除了“必须处于水中或雨中”的前置条件：陆地上、下界、末地等任何环境满足蓄力时长（10 tick）即可冲刺。</li>
 * </ul>
 *
 * <p>激流冲刺自身的攻击伤害同样为原来的 3 倍：{@code startAutoSpinAttack(20, 8.0F × 3, stack)} = 24.0F。</p>
 */
public class DarkMatterTridentItem extends TridentItem {
    public static final double MELEE_ATTACK_DAMAGE = 26.0D;

    public DarkMatterTridentItem(Properties properties) {
        super(properties);
    }

    /** 近战属性：伤害修饰符 8.0 → 26.0，其余与 {@link TridentItem#createAttributes()} 一致。 */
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

    private static boolean isTooDamagedToUse(ItemStack stack) {
        return stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isTooDamagedToUse(stack)) {
            return InteractionResultHolder.fail(stack);
        }
        // 原版这里还有：激流 > 0 且不在水中/雨中 → fail。暗物质强化三叉戟移除该限制。
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int used = this.getUseDuration(stack, entity) - timeLeft;
        if (used < 10) {
            return;
        }
        float spinStrength = EnchantmentHelper.getTridentSpinAttackStrength(stack, player);
        // 原版这里还有：spinStrength > 0 时要求 player.isInWaterOrRain()。暗物质强化三叉戟移除该限制。
        if (isTooDamagedToUse(stack)) {
            return;
        }
        Holder<SoundEvent> sound = EnchantmentHelper.pickHighestLevel(stack, EnchantmentEffectComponents.TRIDENT_SOUND)
                .orElse(SoundEvents.TRIDENT_THROW);
        if (!level.isClientSide) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(entity.getUsedItemHand()));
            if (spinStrength == 0.0F) {
                ThrownTrident thrown = new ThrownTrident(level, player, stack);
                thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.5F, 1.0F);
                if (player.hasInfiniteMaterials()) {
                    thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                }
                level.addFreshEntity(thrown);
                level.playSound(null, thrown, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                if (!player.hasInfiniteMaterials()) {
                    player.getInventory().removeItem(stack);
                }
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        if (spinStrength > 0.0F) {
            // 以下是原版 TridentItem.releaseUsing 的激流冲刺向量计算，未改动。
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
            // 原版激流冲刺伤害为 8.0F；暗物质强化三叉戟同样 ×3 → 24.0F。
            player.startAutoSpinAttack(20, TridentItem.BASE_DAMAGE * 3.0F, stack);
            if (player.onGround()) {
                player.move(MoverType.SELF, new Vec3(0.0, 1.1999999F, 0.0));
            }
            level.playSound(null, player, sound.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }
}
