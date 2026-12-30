package com.superbia.combat;

import com.superbia.item.SuperbiaSpearItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dimensional Rift Spear hit settlement, modelled on the Superbia Integration knife:
 *
 * <ul>
 *   <li>Both vanilla spear attack modes finish in {@link SuperbiaSpearItem#hurtEnemy}: left-click
 *       stabbing is {@code PiercingWeapon.attack -> Player.stabAttack}, and the right-click charge
 *       is {@code KineticWeapon.damageEntities -> stabAttack}.</li>
 *   <li>Vanilla spear {@code stabAttack} still calls {@code hurtEnemy} when the normal hit failed
 *       only because of a shield or invulnerability, because the spear always applies knockback.
 *       {@link SpearAttackHandler} therefore records a confirmed normal hit from
 *       {@code LivingDamageEvent.Post}; only that confirmed hit lets {@link #strike} add one
 *       {@code Float.MAX_VALUE} hit from {@link ModDamageTypes#riftSpear}.</li>
 *   <li>The extra damage type is tagged {@code bypasses_armor} and {@code bypasses_cooldown}; it is
 *       not tagged {@code bypasses_invulnerability}, and fully blocked, invulnerable, cancelled or
 *       dead targets never receive it. Full Superbia armor has no spear-specific handling; its
 *       normal damage guard still applies before any normal hit is confirmed.</li>
 * </ul>
 */
public final class SpearCombat {
    private SpearCombat() {}

    /** Per attacker|target tick marker written when the ordinary spear hit really landed. */
    private static final Map<String, Long> LANDED_NORMAL_HITS = new ConcurrentHashMap<>();

    /** True when the attacker is actually wielding the Dimensional Rift Spear in either hand. */
    public static boolean holdsSpear(Player player) {
        if (player == null) {
            return false;
        }
        return player.getMainHandItem().getItem() instanceof SuperbiaSpearItem
                || player.getOffhandItem().getItem() instanceof SuperbiaSpearItem;
    }

    /**
     * True when this damage attempt is a normal attack from our spear: the vanilla spear damage
     * type plus the spear actually in use (right-click charge uses the used hand, which may be
     * the offhand) or held in the main hand (left-click STAB always uses the main hand).
     */
    public static boolean isSpearAttack(Player attacker, DamageSource source) {
        if (attacker == null || source == null || !source.is(DamageTypes.SPEAR)) {
            return false;
        }
        if (attacker.isUsingItem()) {
            return attacker.getUseItem().getItem() instanceof SuperbiaSpearItem;
        }
        return attacker.getMainHandItem().getItem() instanceof SuperbiaSpearItem;
    }

    /** Records that the ordinary spear hit for this attacker/target landed this tick. */
    public static void markLandedNormalHit(Player attacker, LivingEntity target) {
        if (attacker == null || target == null) {
            return;
        }
        long gameTime = target.level().getGameTime();
        String key = key(attacker, target);
        LANDED_NORMAL_HITS.put(key, gameTime);
        if (LANDED_NORMAL_HITS.size() > 512) {
            LANDED_NORMAL_HITS.entrySet().removeIf(e -> e.getValue() < gameTime - 2);
        }
    }

    private static String key(Player attacker, LivingEntity target) {
        return attacker.getUUID() + "|" + target.getUUID();
    }

    private static boolean consumeLandedNormalHit(Player attacker, LivingEntity target) {
        String key = key(attacker, target);
        Long landedAt = LANDED_NORMAL_HITS.get(key);
        if (landedAt == null || landedAt != target.level().getGameTime()) {
            return false;
        }
        return LANDED_NORMAL_HITS.remove(key, landedAt);
    }

    /**
     * Adds the spear's single {@code Float.MAX_VALUE} armor-bypassing hit, but only after the
     * ordinary spear attack for this target has been confirmed as landed this tick.
     *
     * @return true when the extra damage call was made
     */
    public static boolean strike(Player attacker, LivingEntity target) {
        if (attacker == null || target == null || attacker == target) {
            return false;
        }
        if (!(target.level() instanceof ServerLevel serverLevel) || RawState.removed(target)) {
            return false;
        }
        if (!holdsSpear(attacker) || !consumeLandedNormalHit(attacker, target)) {
            return false;
        }
        if (RawState.deadOrDying(target)) {
            return false;
        }
        target.hurt(ModDamageTypes.riftSpear(serverLevel, attacker), Float.MAX_VALUE);
        return true;
    }
}
