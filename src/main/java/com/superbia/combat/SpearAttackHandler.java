package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * Records when an ordinary Dimensional Rift Spear attack really landed.
 *
 * <p>The vanilla spear {@code stabAttack} applies knockback even when the target blocks the
 * damage fully, and still calls the weapon's {@code hurtEnemy} hook afterwards. A shield that
 * blocks the whole hit, invulnerability, a cancelled incoming-damage event or a dead target must
 * therefore prevent the spear's extra strike even though {@code hurtEnemy} runs. Listening to
 * {@link LivingDamageEvent.Post} observes the real damage pipeline: the event only fires after
 * the target passed invulnerability/cancellation checks, and a fully blocked hit reports
 * {@code blockedDamage >= originalDamage}. Only a confirmed normal hit is recorded for
 * {@link SpearCombat#strike} to consume in the same call chain.</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SpearAttackHandler {
    private SpearAttackHandler() {}

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        if (!event.getSource().is(DamageTypes.SPEAR)) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof Player attacker)) {
            return;
        }
        if (!SpearCombat.isSpearAttack(attacker, event.getSource())) {
            return;
        }
        if (event.getOriginalDamage() <= 0.0F
                || event.getBlockedDamage() >= event.getOriginalDamage()) {
            return;                         // 0-damage tap or a full shield block is not a hit
        }
        SpearCombat.markLandedNormalHit(attacker, target);
    }
}
