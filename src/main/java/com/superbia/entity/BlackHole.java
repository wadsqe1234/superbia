package com.superbia.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 展开后的微型黑洞：一个纯逻辑 + 纯渲染的实体。
 *
 * <h2>行为</h2>
 * <ul>
 *   <li>寿命 {@value #LIFETIME} tick（= 5 秒），到时消失；</li>
 *   <li>每 tick 把 {@value #PULL_RADIUS} 格内的**生物与掉落物**拉向中心，
 *       距离越近牵引越强；</li>
 *   <li>不可选中、不可推动、无重力、无碰撞；</li>
 *   <li>外观是一个直径约 1.8 格（≈ 玩家身高）的黑色球体 + 紫色吸积盘（见客户端渲染器）。</li>
 * </ul>
 */
public class BlackHole extends Entity {
    /** 存活时间：5 秒。 */
    public static final int LIFETIME = 100;
    /** 牵引半径（格）。 */
    public static final double PULL_RADIUS = 16.0;
    /** 渲染球半径（直径 ≈ 1.8 格）。 */
    public static final float VISUAL_RADIUS = 0.9F;

    private int life = LIFETIME;

    public BlackHole(EntityType<? extends BlackHole> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 无同步数据
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        this.life = input.getIntOr("Life", 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("Life", this.life);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** Non-selectable logic-only entity: it never accepts damage. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();

        if (life-- <= 0) {
            if (level().isClientSide()) {
                clientBurst();
            }
            discard();
            return;
        }

        if (level().isClientSide()) {
            clientParticles();
            return;
        }

        Vec3 center = position();
        var box = getBoundingBox().inflate(PULL_RADIUS);
        for (Entity target : level().getEntities(this, box,
                e -> e.isAlive() && !(e instanceof BlackHole) && (e instanceof LivingEntity || e instanceof ItemEntity))) {
            Vec3 toCenter = center.subtract(target.position());
            double dist = toCenter.length();
            if (dist < 0.25 || dist > PULL_RADIUS) {
                continue;
            }
            double strength = 0.55 * (1.0 - dist / PULL_RADIUS) + 0.08;
            Vec3 pull = toCenter.normalize().scale(strength);
            target.setDeltaMovement(target.getDeltaMovement().add(pull));
            target.hurtMarked = true;               // 让客户端同步速度（玩家必需）
        }
    }

    private void clientParticles() {
        if (random.nextInt(2) != 0) {
            return;
        }
        double a = random.nextDouble() * Math.PI * 2.0;
        double r = 1.2 + random.nextDouble() * 2.2;
        double x = getX() + Math.cos(a) * r;
        double z = getZ() + Math.sin(a) * r;
        double y = getY() + (random.nextDouble() - 0.5) * 1.6;
        level().addParticle(ParticleTypes.PORTAL, x, y, z, -Math.cos(a) * 0.4, 0.1, -Math.sin(a) * 0.4);
    }

    private void clientBurst() {
        for (int i = 0; i < 40; i++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double r = 0.4 + random.nextDouble() * 2.0;
            level().addParticle(ParticleTypes.PORTAL,
                    getX() + Math.cos(a) * r, getY() + (random.nextDouble() - 0.5) * 1.5,
                    getZ() + Math.sin(a) * r,
                    Math.cos(a) * 0.2, 0.15, Math.sin(a) * 0.2);
        }
    }
}
