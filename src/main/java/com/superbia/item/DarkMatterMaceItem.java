package com.superbia.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SimpleExplosionDamageCalculator;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * 暗物质强化重锤。
 *
 * <ul>
 *   <li><b>近战</b>：基础攻击伤害修饰符 +17（玩家基础 1 → 面板 18）；攻击速度保持原版重锤的 -3.4。</li>
 *   <li><b>下落攻击</b>：原版重锤的 {@code getAttackDamageBonus} 下落加成（随 fallDistance 分段：
 *       ≤3 → 4f；3~8 → 12+2(f−3)；>8 → 22+(f−8)）整体 ×2；Density（密度）附魔仍按原版以
 *       {@code modifyFallBasedDamage × fallDistance} 正常叠加（不翻倍）。暴击/护甲等后续结算照旧。</li>
 *   <li><b>下落攻击范围伤害</b>：重击成功命中主目标后，对主目标周围 {@link #SMASH_AOE_RADIUS} 格内所有敌对生物
 *       （{@link Enemy}，排除主目标与玩家自身）造成与主目标相同的原始伤害（取自受击事件中的攻击伤害，不再乘下落加成；
 *       每个目标各自按自身护甲/抗性等结算），主目标不会受到第二次伤害。见 {@link #hurtEnemy} 与
 *       {@link DarkMatterMaceEvents#onIncomingDamage}。</li>
 *   <li><b>摔落免疫</b>：见 {@code DarkMatterMaceEvents.onLivingFall}——主手持有本重锤时玩家不受任何摔落伤害。</li>
 *   <li><b>右键蓄力风弹起跳</b>：只要求开始蓄力时站在地面上；蓄力过程中离地不会中断蓄力。
 *       持续 {@link #CHARGE_TICKS} tick（0.5 秒）后自动完成（{@link #finishUsingItem}），在玩家脚下触发一次风弹同款爆炸，
 *       触发后进入 {@link #COOLDOWN_TICKS} tick（1 秒）的物品冷却：
 *       {@link InstantWindBurst} 继承 {@link WindCharge} 并重写 {@code explode(Vec3)}，沿用原版风弹的爆炸参数
 *       （半径 1.2、不对实体造成伤害、不破坏方块、风弹免疫方块标签、GUST_EMITTER_SMALL/LARGE 粒子与
 *       {@code WIND_CHARGE_BURST} 音效），但击退倍率使用 {@link #WIND_BURST_KNOCKBACK_MULTIPLIER} = 2.44F
 *       （原版风弹 1.22F × 2）→ 冲击/弹起推力约为原版风弹的两倍。爆炸中心为玩家脚底（{@code player.position()}），
 *       玩家自身被原地向上弹起（并推开周围实体）。</li>
 * </ul>
 */
public class DarkMatterMaceItem extends MaceItem {
    /** 近战攻击力修饰符（玩家基础 1 → 面板 18）。 */
    public static final double MELEE_ATTACK_DAMAGE = 17.0D;
    /** 右键蓄力时长（tick）：0.5 秒。 */
    public static final int CHARGE_TICKS = 10;
    /** 风弹触发后的物品冷却时长（tick）：1 秒。 */
    public static final int COOLDOWN_TICKS = 20;
    /** 风弹爆炸半径（格），与原版风弹一致。 */
    public static final float WIND_BURST_RADIUS = 1.2F;
    /** 风弹击退倍率：原版风弹为 1.22F，这里取其两倍 → 双倍推力（玩家弹得更高、周围实体被推得更远）。 */
    public static final float WIND_BURST_KNOCKBACK_MULTIPLIER = 2.44F;
    /** 下落攻击基础加成倍率。 */
    public static final float SMASH_BASE_MULTIPLIER = 2.0F;
    /** 下落攻击的范围伤害半径（格），与 Superbia 弓一致。 */
    public static final double SMASH_AOE_RADIUS = 4.0D;

    /** 主目标受伤前记录的“本次下落攻击伤害”，供 hurtEnemy 时给周围敌对生物造成同数值伤害。 */
    private static final Map<Integer, PendingSmash> PENDING_SMASH = new HashMap<>();
    /** 正在结算范围伤害时置位，避免范围伤害的受击事件反过来覆盖/重新记录主目标伤害。 */
    private static boolean applyingAreaDamage = false;

    private record PendingSmash(int targetId, float damage, long gameTime) {
    }

    public DarkMatterMaceItem(Properties properties) {
        super(properties);
    }

    /** 近战属性：伤害修饰符 5.0 → 17.0，攻击速度仍 -3.4F，其余与 {@link MaceItem#createAttributes()} 一致。 */
    public static ItemAttributeModifiers createAttributes() {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, MELEE_ATTACK_DAMAGE,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED,
                        new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -3.4F,
                                AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .build();
    }

    /**
     * 下落攻击加成：原版重锤的分段下落加成 ×2，Density 仍按原版叠加一次。
     */
    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        if (!(source.getDirectEntity() instanceof LivingEntity attacker) || !canSmashAttack(attacker)) {
            return 0.0F;
        }
        double fallDistance = attacker.fallDistance;
        double vanillaBonus;
        if (fallDistance <= 3.0D) {
            vanillaBonus = 4.0D * fallDistance;
        } else if (fallDistance <= 8.0D) {
            vanillaBonus = 12.0D + 2.0D * (fallDistance - 3.0D);
        } else {
            vanillaBonus = 22.0D + fallDistance - 8.0D;
        }
        float bonus = (float) (vanillaBonus * SMASH_BASE_MULTIPLIER);
        if (attacker.level() instanceof ServerLevel serverLevel) {
            bonus += EnchantmentHelper.modifyFallBasedDamage(serverLevel, attacker.getWeaponItem(), target, source, 0.0F)
                    * fallDistance;
        }
        return bonus;
    }

    // ── 下落攻击范围伤害 ────────────────────────────────────────────────────

    /** 由 DarkMatterMaceEvents.onIncomingDamage 在玩家下落攻击命中主目标前调用，记录本次原始伤害。 */
    public static void recordSmashHit(LivingEntity attacker, LivingEntity target, float amount) {
        if (attacker.level() instanceof ServerLevel serverLevel && amount > 0.0F) {
            long now = serverLevel.getGameTime();
            // 清理未走到 hurtEnemy 的过期记录（例如主目标被其他效果取消、或攻击非活体目标），避免残留。
            PENDING_SMASH.entrySet().removeIf(entry -> now - entry.getValue().gameTime() > 2L);
            PENDING_SMASH.put(attacker.getId(), new PendingSmash(target.getId(), amount, now));
        }
    }

    /** 范围伤害结算期间为 true（受击事件监听器据此跳过记录）。 */
    public static boolean isApplyingAreaDamage() {
        return applyingAreaDamage;
    }

    /**
     * 重击成功命中后：对主目标周围 {@link #SMASH_AOE_RADIUS} 格内所有敌对生物造成与主目标相同的原始伤害
     * （不是二次乘下落加成；每个目标各自按自身护甲/抗性等结算），主目标与攻击者自身都不会被再次命中。
     */
    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // Target 26 MaceItem.hurtEnemy is void; ItemStack/Player only invokes it for a
        // successful server-side weapon hit and separately runs postHurtEnemy.
        super.hurtEnemy(stack, target, attacker);
        if (attacker instanceof ServerPlayer serverPlayer && canSmashAttack(serverPlayer)) {
            float damage = takePendingSmash(serverPlayer, target);
            if (damage > 0.0F) {
                applySmashAreaDamage(serverPlayer, target, damage);
            }
        }
    }

    private static float takePendingSmash(LivingEntity attacker, LivingEntity target) {
        PendingSmash pending = PENDING_SMASH.remove(attacker.getId());
        if (pending == null || pending.targetId() != target.getId()) {
            return 0.0F;
        }
        if (attacker.level() instanceof ServerLevel serverLevel
                && serverLevel.getGameTime() - pending.gameTime() > 1L) {
            return 0.0F;
        }
        return pending.damage();
    }

    private static void applySmashAreaDamage(ServerPlayer attacker, LivingEntity primary, float damage) {
        if (!(attacker.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 center = primary.position();
        double radiusSq = SMASH_AOE_RADIUS * SMASH_AOE_RADIUS;
        List<LivingEntity> nearby = serverLevel.getEntitiesOfClass(LivingEntity.class,
                primary.getBoundingBox().inflate(SMASH_AOE_RADIUS),
                e -> e instanceof Enemy && e.isAlive() && e != primary && e != attacker
                        && e.distanceToSqr(center) <= radiusSq);
        DamageSource source = attacker.damageSources().playerAttack(attacker);
        applyingAreaDamage = true;
        try {
            for (LivingEntity enemy : nearby) {
                enemy.hurt(source, damage);
            }
        } finally {
            applyingAreaDamage = false;
        }
    }

    // ── 右键蓄力风弹起跳 ────────────────────────────────────────────────────

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Only the start requires ground; once charging begins, leaving the ground does not cancel.
        if (!player.onGround() || player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return CHARGE_TICKS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.SPEAR;
    }

    /**
     * 蓄力满 {@link #CHARGE_TICKS} tick 自动完成：在玩家当前脚下位置触发一次原版风弹爆炸（仅服务端执行），
     * 并进入 {@link #COOLDOWN_TICKS} tick 冷却。蓄力开始后即使离地也不会中断或取消触发。
     */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level instanceof ServerLevel serverLevel && entity instanceof Player player) {
            InstantWindBurst burst = new InstantWindBurst(serverLevel);
            burst.trigger(player.position());
            player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
        }
        return stack;
    }

    /**
     * 瞬发风弹爆炸；不加入世界、不参与 tick。
     * 参数照抄原版 {@link WindCharge}：半径 1.2、不伤害实体、不破坏方块、免疫方块标签、原版粒子与音效；
     * 唯一改动是把 {@link SimpleExplosionDamageCalculator} 的 knockbackMultiplier 从原版 1.22 提高到
     * {@link #WIND_BURST_KNOCKBACK_MULTIPLIER}（2.44）—— 爆炸击退的位移增量与该倍率线性成正比，因此推力翻倍。
     */
    private static final class InstantWindBurst extends WindCharge {
        /** 延迟到首次触发时（世界标签已绑定）再构造，保证免疫方块标签正确解析。 */
        private static final ExplosionDamageCalculator CALCULATOR = new SimpleExplosionDamageCalculator(
                true,
                false,
                Optional.of(WIND_BURST_KNOCKBACK_MULTIPLIER),
                BuiltInRegistries.BLOCK.get(BlockTags.BLOCKS_WIND_CHARGE_EXPLOSIONS).map(Function.identity()));

        InstantWindBurst(Level level) {
            super(EntityType.WIND_CHARGE, level);
        }

        void trigger(Vec3 pos) {
            this.setPos(pos);
            this.explode(pos);
        }

        @Override
        protected void explode(Vec3 pos) {
            this.level().explode(this, null, CALCULATOR,
                    pos.x, pos.y, pos.z,
                    WIND_BURST_RADIUS, false, Level.ExplosionInteraction.TRIGGER,
                    ParticleTypes.GUST_EMITTER_SMALL, ParticleTypes.GUST_EMITTER_LARGE,
                    WeightedList.of(),
                    SoundEvents.WIND_CHARGE_BURST);
        }
    }
}
