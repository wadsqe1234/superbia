package com.superbia.combat;

import com.superbia.event.SuperbiaSetGuard;
import com.superbia.item.SuperbiaSpearItem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dimensional Rift Spear hit arbitration, mirroring the sword's kill semantics:
 *
 * <ul>
 *   <li>A player in a full Superbia armor set (or its grace window) takes only the spear's flat
 *       fixed damage of {@link SuperbiaSetGuard#SPEAR_VS_ARMOR_DAMAGE} (5), tracked through the
 *       same deficit ledger the sword uses (10);</li>
 *   <li>Any other living target is force-killed through {@link SwordKills#kill} (same source,
 *       death message and kill guarantee as the sword).</li>
 * </ul>
 *
 * <p>Both vanilla spear attack modes reach this class: left-click stabbing is
 * {@code PiercingWeapon.attack} (server STAB action, sent only after the vanilla
 * {@code MINIMUM_ATTACK_CHARGE} gate is satisfied) and the right-click charge is
 * {@code KineticWeapon.damageEntities}; both deal damage through the attacker's
 * {@code stabAttack}, so {@code SpearAttackHandler} sees {@code LivingIncomingDamageEvent} and
 * {@link SuperbiaSpearItem#hurtEnemy} is the backup hook. The same-tick guard keeps one hit from
 * being settled twice.</p>
 */
public final class SpearCombat {
    private SpearCombat() {}

    /** Per attacker|target tick guard for non-guarded kills (guarded hits dedupe in SuperbiaSetGuard). */
    private static final Map<String, Long> LAST_STRIKE = new ConcurrentHashMap<>();

    /** True when the attacker is actually wielding the Dimensional Rift Spear in either hand. */
    public static boolean holdsSpear(Player player) {
        if (player == null) {
            return false;
        }
        return player.getMainHandItem().getItem() instanceof SuperbiaSpearItem
                || player.getOffhandItem().getItem() instanceof SuperbiaSpearItem;
    }

    /**
     * True when this damage attempt is a spear attack from our spear: the vanilla spear damage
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

    /**
     * Settle one spear hit on {@code target}.
     *
     * @return true when this call actually settled damage or the kill
     */
    public static boolean strike(Player attacker, LivingEntity target) {
        if (attacker == null || target == null || attacker == target) {
            return false;
        }
        if (target.level().isClientSide() || RawState.removed(target)) {
            return false;
        }
        if (!holdsSpear(attacker)) {
            return false;
        }
        if (target instanceof Player victim && SuperbiaSetGuard.isGuarded(victim)) {
            // Full Superbia set (or grace window): flat fixed damage of 5, same deficit ledger as the sword.
            return SuperbiaSetGuard.applySpearHit(attacker, victim);
        }
        if (RawState.deadOrDying(target)) {
            return false;
        }
        long gameTime = target.level().getGameTime();
        String key = attacker.getUUID() + "|" + target.getUUID();
        Long last = LAST_STRIKE.get(key);
        if (last != null && last == gameTime) {
            return false;
        }
        LAST_STRIKE.put(key, gameTime);
        if (LAST_STRIKE.size() > 512) {
            LAST_STRIKE.entrySet().removeIf(e -> e.getValue() < gameTime - 2);
        }
        SwordKills.kill(target, attacker);
        return true;
    }

    /** Exposed for probes/tests: clears the same-tick strike guard. */
    public static void clearStrikeGuard() {
        LAST_STRIKE.clear();
    }
}
