package com.superbia.combat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** 傲慢之剑击杀：统一使用专属伤害类型，并让死亡信息读取到该来源。 */
public final class SwordKills {
    private SwordKills() {}

    public static DamageSource source(Player attacker) {
        return ModDamageTypes.superbiaSword(attacker.level(), attacker);
    }

    /** 把伤害来源写入目标的战斗记录，供原版死亡信息使用。 */
    public static void recordSource(Entity target, DamageSource source) {
        Entity owner = ForceKill.resolveOwner(target);
        if (owner instanceof LivingEntity living) {
            living.getCombatTracker().recordDamage(source, 1.0F);
        }
    }

    /** 以傲慢之剑的专属来源强制击杀目标。 */
    public static String kill(Entity target, Player attacker) {
        DamageSource source = source(attacker);
        recordSource(target, source);
        return ForceKill.kill(target, source);
    }
}
