package com.superbia.entity;

import com.superbia.combat.RawState;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 测试实体：模拟"自定义血量 + 免疫常规击杀"的 Boss，用来验证 {@code ForceKill} 第 2 层
 * （结构自适应）是否真的能通用地找到"与血量同步的通道"。
 *
 * 使得常规手段无法将其击杀：
 *   * {@code hurt} 恒返回 false（不吃伤害）；
 *   * {@code setHealth} 空实现（外部写血量无效）；
 *   * {@code die} 空实现（不会被 die() 弄死）；
 *   * 自身维护 {@code mirrorHealth} 字段，每 tick 与真实血量同步；
 * {@code setMirrorHealth(0)} 是唯一有效的击杀通道；
 *
 * 继承 {@link Cow}（友好生物）而不是僵尸：僵尸实现 {@code Enemy}，和平模式会把它们全部清除，
 * 便于测试；牛不会被和平模式清掉。
 *
 * 用法： {@code /summon superbia:mirror_dummy}
 */
public class MirrorDummy extends Cow {
    /** 与血量同步的镜像通道（ForceKill 第 2 层要找的就是它）。 */
    private float mirrorHealth;

    public MirrorDummy(EntityType<? extends Cow> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.mirrorHealth = RawState.health(this);
    }

    @Override
    protected void registerGoals() {
        // 不主动行动，便于测试
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void setHealth(float health) {
        // 外部写血量无效
    }

    @Override
    public void die(DamageSource source) {
        // 不响应 die()
    }

    @Override
    public void tick() {
        super.tick();
        this.mirrorHealth = RawState.health(this);
    }

    public float getMirrorHealth() {
        return this.mirrorHealth;
    }

    /** 唯一合法的死亡入口：镜像血量归零 → 移除自身。 */
    public void setMirrorHealth(float value) {
        this.mirrorHealth = value;
        if (value <= 0.0F) {
            this.remove(Entity.RemovalReason.KILLED);
        }
    }
}
