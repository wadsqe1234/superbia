package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Dimensional Rift Spear kill arbitration for both vanilla spear attack modes.
 *
 * <p>Left-click stabbing ({@code PiercingWeapon.attack}) and the right-click charge
 * ({@code KineticWeapon.damageEntities}) both deal their damage through
 * {@code Player.stabAttack -> LivingEntity.hurtServer}, which fires
 * {@link LivingIncomingDamageEvent}. At HIGHEST priority with {@code receiveCanceled = true}
 * this handler runs before damage is applied (and still runs if the Superbia full-set guard
 * already canceled the vanilla hit), cancels the ordinary spear damage and hands the hit to
 * {@link SpearCombat#strike}: guarded full-set players lose exactly 5, everything else dies
 * like the sword. The vanilla {@code MINIMUM_ATTACK_CHARGE} gate stays untouched, so a
 * left-click stab is only ever attempted when the spear's attack cooldown is ready.</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SpearAttackHandler {
    private SpearAttackHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || target.level().isClientSide()) {
            return;
        }
        if (VetoOverride.isPending(target)) {
            return;                         // our own force-kill follow-up hit, never re-arbitrate it
        }
        if (!(event.getSource().getEntity() instanceof Player attacker)) {
            return;
        }
        if (!SpearCombat.isSpearAttack(attacker, event.getSource())) {
            return;
        }
        event.setCanceled(true);
        SpearCombat.strike(attacker, target);
    }
}
