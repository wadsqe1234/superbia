package com.superbia.entity;

import com.google.common.collect.Lists;
import com.superbia.ModEntities;
import com.superbia.ModParticles;
import com.superbia.combat.ModDamageTypes;
import com.superbia.item.DarkMatterCrossbowItem;
import com.superbia.mixin.AbstractArrowAccessor;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

/**
 * 暗物质强化弩射出的箭。
 *
 * <ul>
 *   <li><b>外观</b>：沿用原版箭实体模型/形状/贴图布局，贴图为紫黑配色（dark_matter_arrow.png）；
 *       玩家射出时带暴击标记（同步字段 DATA_CRIT），飞行中在原版暴击粒子位置生成偏紫的
 *       {@link ModParticles#VIOLET_CRIT}，并保留原版暴击随机加伤。</li>
 *   <li><b>基础伤害</b>：原版弩箭 baseDamage = 2.0，这里设为 6.0（×3）；再乘箭速、经附魔修正并叠加暴击随机值。</li>
 *   <li><b>独立伤害类型</b> {@code superbia:crossbow}：直接实体为 null、伤害类型不带弹射物标签，
 *       从而无视末影人的弹射物闪避与凋灵半血以下的弹射物免疫（原版这两处分别检查 IS_PROJECTILE 标签与直接实体类型）。
 *       附魔条件仍用原版 arrow 来源计算（力量/冲击等的 direct_attacker ∈ #minecraft:arrows 条件可正常工作）。</li>
 *   <li><b>穿透</b>：复用原版 AbstractArrow 的 piercingIgnoreEntityIds / piercedAndKilledEntities（通过访问器 mixin），
 *       所以多重射击与穿透附魔按原版规则同时生效；受击无敌时间由 {@code #minecraft:bypasses_cooldown} 标签对 crossbow 伤害跳过。</li>
 *   <li>不可拾取（避免把不可用的原版箭塞回背包）；插在生物上的箭仍按原版渲染。</li>
 * </ul>
 */
public class DarkMatterArrow extends AbstractArrow {
    /** 原版弩箭基础伤害 2.0 的 3 倍。 */
    public static final double BASE_DAMAGE = 6.0D;
    /** 命中方块后停留的 tick 数（与 SuperbiaArrow 同步）。 */
    public static final int GROUND_LIFETIME_TICKS = 20;

    /** 暴击标记（同步到客户端）：控制紫色拖尾粒子与暴击随机加伤；不启用原版白色暴击粒子。 */
    private static final EntityDataAccessor<Boolean> DATA_CRIT =
            SynchedEntityData.defineId(DarkMatterArrow.class, EntityDataSerializers.BOOLEAN);

    public DarkMatterArrow(EntityType<? extends DarkMatterArrow> type, Level level) {
        super(type, level);
    }

    public DarkMatterArrow(Level level, LivingEntity shooter, ItemStack weaponStack) {
        // 传入 weaponStack：AbstractArrow 会据此计算穿透等级（Piercing）并执行 onProjectileSpawned 附魔效果；
        // 拾取物栈仅作占位，实际拾取已被禁用。
        super(ModEntities.DARK_MATTER_ARROW.get(), shooter, level, new ItemStack(Items.ARROW), weaponStack);
        this.setBaseDamage(BASE_DAMAGE);
        this.setSoundEvent(SoundEvents.CROSSBOW_HIT);
        // super 构造器里的 setOwner(player) 会把 DISALLOWED 改成 ALLOWED，所以必须在 super 之后再设回来。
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

    public void setDarkMatterCrit(boolean crit) {
        this.entityData.set(DATA_CRIT, crit);
    }

    public boolean isDarkMatterCrit() {
        return this.entityData.get(DATA_CRIT);
    }

    /** 禁用原版白色暴击粒子（原版 AbstractArrow.tick 检查 isCritArrow）；暴击表现全部由 DATA_CRIT 驱动。 */
    @Override
    public boolean isCritArrow() {
        return false;
    }

    /** Custom helper (target removed the upstream shotFromCrossbow override point). */
    public boolean shotFromCrossbow() {
        ItemStack weapon = this.getWeaponItem();
        return weapon != null && weapon.getItem() instanceof DarkMatterCrossbowItem;
    }

    @Override
    public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("DarkMatterCrit", this.isDarkMatterCrit());
    }

    @Override
    public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_CRIT, input.getBooleanOr("DarkMatterCrit", false));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isDarkMatterCrit() && !this.isInGround() && !this.isRemoved()) {
            Vec3 velocity = this.getDeltaMovement();
            double dx = velocity.x;
            double dy = velocity.y;
            double dz = velocity.z;
            for (int i = 0; i < 4; i++) {
                this.level().addParticle(ModParticles.VIOLET_CRIT.get(),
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

    @Override
    protected void onHitBlock(BlockHitResult hitResult) {
        super.onHitBlock(hitResult);
        this.setDarkMatterCrit(false);
    }

    @Override
    protected void onHitEntity(EntityHitResult hitResult) {
        Entity target = hitResult.getEntity();
        AbstractArrowAccessor accessor = (AbstractArrowAccessor) (Object) this;

        // 穿透去重必须在两端都做：AbstractArrow.tick 在客户端与服务端都会跑命中循环。
        // 如果只在 ServerLevel 记录被忽略的实体，客户端在穿透箭碰到生物时会反复命中同一目标、永远跳不出
        // tick 里的 while 循环，表现为客户端白屏卡死（本次 21:16 左右实测问题的根因）。
        if (this.getPierceLevel() > 0) {
            if (accessor.superbia$getPiercingIgnoreEntityIds() == null) {
                accessor.superbia$setPiercingIgnoreEntityIds(new IntOpenHashSet(5));
            }
            if (accessor.superbia$getPiercedAndKilledEntities() == null) {
                accessor.superbia$setPiercedAndKilledEntities(Lists.newArrayListWithCapacity(5));
            }
            if (accessor.superbia$getPiercingIgnoreEntityIds().size() >= this.getPierceLevel() + 1) {
                this.discard();
                return;
            }
            accessor.superbia$getPiercingIgnoreEntityIds().add(target.getId());
        }

        if (!(this.level() instanceof ServerLevel serverLevel)) {
            // 客户端只做表现同步：普通箭命中即消失，穿透箭记下忽略目标后继续飞行（伤害只在服务端结算）。
            if (this.getPierceLevel() <= 0) {
                this.discard();
            }
            return;
        }
        Entity owner = this.getOwner();
        ItemStack weapon = this.getWeaponItem();

        // 原版 arrow 伤害来源：仅用于附魔数值/击退/命中后效条件（保持 direct_attacker 是箭实体，提供器标签条件成立）。
        DamageSource effectSource = this.damageSources().arrow(this, owner != null ? owner : this);
        // Target removed the baseDamage getter; this projectile has a fixed custom base.
        double base = BASE_DAMAGE;
        if (weapon != null && !weapon.isEmpty()) {
            base = EnchantmentHelper.modifyDamage(serverLevel, weapon, target, effectSource, (float) base);
        }
        float speed = (float) this.getDeltaMovement().length();
        int damage = Mth.ceil(Mth.clamp((double) speed * base, 0.0D, 2147483647.0D));

        if (this.isDarkMatterCrit()) {
            long bonus = this.random.nextInt(damage / 2 + 2);
            damage = (int) Math.min(bonus + (long) damage, 2147483647L);
        }

        if (owner instanceof LivingEntity livingOwner) {
            livingOwner.setLastHurtMob(target);
        }

        boolean enderman = target.getType() == EntityType.ENDERMAN;
        int previousFireTicks = target.getRemainingFireTicks();
        if (this.isOnFire() && !enderman) {
            target.igniteForSeconds(5.0F);
        }

        // 真正的伤害使用自定义来源：不弹射物标签、直接实体为 null，因此不被末影人闪避 / 凋灵半血免疫拦截。
        DamageSource hurtSource = ModDamageTypes.crossbow(serverLevel, owner, this.position());
        if (target.hurtServer(serverLevel, hurtSource, (float) damage)) {
            // 注意：与原版不同，末影人命中成功后不再直接 return —— 它已被正常击中，箭应按普通目标继续结算（穿透/消失）。
            if (target instanceof LivingEntity living) {
                // 不写入 arrowCount：命中后不留下原版外观的插箭（与 SuperbiaArrow 一致）。
                this.doKnockback(living, effectSource);
                EnchantmentHelper.doPostAttackEffectsWithItemSource(serverLevel, living, effectSource, weapon);
                this.doPostHurtEffects(living);
                if (living != owner && living instanceof Player && owner instanceof ServerPlayer serverPlayer && !this.isSilent()) {
                    serverPlayer.connection.send(new ClientboundGameEventPacket(
                            ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND, 0.0F));
                }
                List<Entity> killed = accessor.superbia$getPiercedAndKilledEntities();
                if (!living.isAlive() && killed != null) {
                    killed.add(living);
                }
                if (owner instanceof ServerPlayer serverPlayer) {
                    if (killed != null && this.shotFromCrossbow()) {
                        CriteriaTriggers.KILLED_BY_ARROW.trigger(serverPlayer, killed, weapon);
                    } else if (!living.isAlive() && this.shotFromCrossbow()) {
                        CriteriaTriggers.KILLED_BY_ARROW.trigger(serverPlayer, Collections.singletonList(living), weapon);
                    }
                }
            }
            this.playSound(this.getHitGroundSoundEvent(), 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
            if (this.getPierceLevel() <= 0) {
                this.discard();
            }
        } else {
            target.setRemainingFireTicks(previousFireTicks);
            this.deflect(ProjectileDeflection.REVERSE, target, EntityReference.of(owner), false);
            this.setDeltaMovement(this.getDeltaMovement().scale(0.2D));
            if (this.getDeltaMovement().lengthSqr() < 1.0E-7D) {
                this.discard();
            }
        }
    }
}
