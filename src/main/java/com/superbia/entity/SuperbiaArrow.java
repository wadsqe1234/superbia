package com.superbia.entity;

import com.superbia.ModEntities;
import com.superbia.ModParticles;
import com.superbia.combat.ModDamageTypes;
import com.superbia.item.SuperbiaBowItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 傲慢之弓射出的箭。
 *
 * <p>主目标与命中位置周围 {@link SuperbiaBowItem#AOE_RADIUS} 格内的敌对生物受同一数值的伤害；
 * 主目标在初次命中后还会额外承受 {@link SuperbiaBowItem#PRIMARY_ECHO_HITS} 次同数值伤害，
 * 范围目标不会获得追加伤害。伤害使用 {@code superbia:bow} 独立类型（非弹射物标签、末影人不闪避、
 * Wither 半血不免疫），该类型通过伤害标签无视护甲，各目标再按抗性等其他规则结算。
 * 命中方块后不可拾取、停留 20 tick 后消失；命中实体不会留下插在身上的箭。</p>
 */
public class SuperbiaArrow extends AbstractArrow {
    /** 命中方块后停留的 tick 数。 */
    public static final int GROUND_LIFETIME_TICKS = 20;

    /** 满弦暴击标记（同步到客户端）：只用于伤害随机与冷钢暴击粒子，不启用原版白色暴击粒子。 */
    private static final EntityDataAccessor<Boolean> DATA_CRIT =
            SynchedEntityData.defineId(SuperbiaArrow.class, EntityDataSerializers.BOOLEAN);
    /** Target removed AbstractArrow#getBaseDamage; retain the charged bow's custom base for hit math/save. */
    private double superbiaBaseDamage = 2.0D;

    public SuperbiaArrow(EntityType<? extends SuperbiaArrow> type, Level level) {
        super(type, level);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }

    public SuperbiaArrow(Level level, LivingEntity shooter, ItemStack bowStack, double baseDamage) {
        super(ModEntities.SUPERBIA_ARROW.get(), shooter.getX(), shooter.getEyeY() - 0.1F, shooter.getZ(),
                level, new ItemStack(Items.ARROW), bowStack);
        this.setOwner(shooter);
        this.superbiaBaseDamage = baseDamage;
        this.setBaseDamage(baseDamage);
        this.pickup = AbstractArrow.Pickup.DISALLOWED;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.ARROW);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CRIT, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isSuperbiaCrit() && !this.isInGround() && !this.isRemoved()) {
            Vec3 velocity = this.getDeltaMovement();
            double dx = velocity.x;
            double dy = velocity.y;
            double dz = velocity.z;
            for (int i = 0; i < 4; i++) {
                this.level().addParticle(ModParticles.STEEL_CRIT.get(),
                        this.getX() + dx * (double) i / 4.0D,
                        this.getY() + dy * (double) i / 4.0D,
                        this.getZ() + dz * (double) i / 4.0D,
                        -dx, -dy + 0.2D, -dz);
            }
        }
        if (this.isInGround() && this.inGroundTime >= GROUND_LIFETIME_TICKS) {
            this.discard();
        }
    }

    public void setSuperbiaCrit(boolean crit) {
        this.entityData.set(DATA_CRIT, crit);
    }

    public boolean isSuperbiaCrit() {
        return this.entityData.get(DATA_CRIT);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("SuperbiaCrit", this.isSuperbiaCrit());
        output.putDouble("SuperbiaBaseDamage", this.superbiaBaseDamage);
    }

    @Override
    public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_CRIT, input.getBooleanOr("SuperbiaCrit", false));
        this.superbiaBaseDamage = input.getDoubleOr("SuperbiaBaseDamage", 2.0D);
    }

    @Override
    protected void onHitEntity(EntityHitResult hitResult) {
        Entity target = hitResult.getEntity();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            this.discard();
            return;
        }
        Entity owner = this.getOwner();
        ItemStack weapon = this.getWeaponItem();
        // 仅用于附魔条件（力量/冲击要求 direct_attacker 属于 #minecraft:arrows），不用于实际 hurt
        DamageSource effectSource = this.damageSources().arrow(this, owner != null ? owner : this);
        DamageSource hurtSource = ModDamageTypes.bow(serverLevel, owner, this.position());

        double base = this.superbiaBaseDamage;
        if (weapon != null && !weapon.isEmpty()) {
            base = EnchantmentHelper.modifyDamage(serverLevel, weapon, target, effectSource, (float) base);
        }
        float speed = (float) this.getDeltaMovement().length();
        int damage = Mth.ceil(Mth.clamp((double) speed * base, 0.0D, 2147483647.0D));
        if (this.isSuperbiaCrit()) {
            long bonus = this.random.nextInt(damage / 2 + 2);
            damage = (int) Math.min(bonus + (long) damage, 2147483647L);
        }

        if (owner instanceof LivingEntity livingOwner) {
            livingOwner.setLastHurtMob(target);
        }

        int previousFireTicks = target.getRemainingFireTicks();
        if (this.isOnFire() && target.getType() != EntityType.ENDERMAN) {
            target.igniteForSeconds(5.0F);
        }

        boolean hit = target.hurtServer(serverLevel, hurtSource, (float) damage);
        if (hit) {
            if (target instanceof LivingEntity living) {
                // 不写入 arrowCount：命中玩家/生物都不留插在身上的箭
                this.doKnockback(living, effectSource);
                EnchantmentHelper.doPostAttackEffectsWithItemSource(serverLevel, living, effectSource, weapon);
                this.doPostHurtEffects(living);
            }
            applyAreaDamage(serverLevel, target, hurtSource, damage, owner);
            // 两次追加伤害只落在最初被箭直接命中的主目标上，不扩散到 applyAreaDamage 的目标。
            // bow 伤害在 #minecraft:bypasses_cooldown 标签中，追加命中也按完整数值结算。
            for (int i = 0; i < SuperbiaBowItem.PRIMARY_ECHO_HITS && target.isAlive(); i++) {
                target.hurtServer(serverLevel, hurtSource, (float) damage);
            }
            this.playSound(SoundEvents.ARROW_HIT, 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
            this.discard();
        } else {
            target.setRemainingFireTicks(previousFireTicks);
            this.discard();
        }
    }

    /** 主目标周围 {@link SuperbiaBowItem#AOE_RADIUS} 格内的敌对生物（不含主目标、射手、玩家与被动生物）受同数值伤害。 */
    private static void applyAreaDamage(ServerLevel level, Entity primary, DamageSource source, int damage, Entity owner) {
        Vec3 center = primary.position();
        double radius = SuperbiaBowItem.AOE_RADIUS;
        double radiusSq = radius * radius;
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class,
                primary.getBoundingBox().inflate(radius),
                e -> e instanceof Enemy && e.isAlive() && e != primary && e != owner
                        && e.distanceToSqr(center) <= radiusSq);
        for (LivingEntity enemy : nearby) {
                enemy.hurtServer(level, source, (float) damage);
        }
    }
}
