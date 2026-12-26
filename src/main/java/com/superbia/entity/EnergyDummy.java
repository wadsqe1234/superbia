package com.superbia.entity;

import com.superbia.combat.RawState;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 第二个测试实体：通道名**完全不含 health/hp/life**（{@code coreEnergy}），
 * 用于验证 {@code ForceKill} 第 2 层是否真的"按结构匹配"而不是按名称。
 *
 * 与 {@link MirrorDummy} 同样难杀：hurt 恒 false、setHealth 空实现、die 空实现，
 * 唯一死法是 {@code setCoreEnergy(0)}。
 *
 * 用法： {@code /summon superbia:energy_dummy}
 */
public class EnergyDummy extends Cow {
    /** 与血量同步的通道，名字完全不像血量。 */
    private float coreEnergy;

    public EnergyDummy(EntityType<? extends Cow> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.coreEnergy = RawState.health(this);
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void setHealth(float health) {
    }

    @Override
    public void die(DamageSource source) {
    }

    @Override
    public void tick() {
        super.tick();
        this.coreEnergy = RawState.health(this);
    }

    public float getCoreEnergy() {
        return this.coreEnergy;
    }

    public void setCoreEnergy(float value) {
        this.coreEnergy = value;
        if (value <= 0.0F) {
            this.remove(Entity.RemovalReason.KILLED);
        }
    }
}
