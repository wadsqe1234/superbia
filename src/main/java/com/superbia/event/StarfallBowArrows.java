package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.combat.ModDamageTypes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 傲慢之弓（自定义箭 {com.superbia.entity.SuperbiaArrow}）的伤害配套：
 * 本弓的伤害不给目标留下受击无敌时间，连射与范围伤害每次都按完整数值结算。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class StarfallBowArrows {
    private StarfallBowArrows() {}

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (ModDamageTypes.isBow(event.getSource()) || ModDamageTypes.isCrossbow(event.getSource())) {
            event.setInvulnerabilityTicks(0);
        }
    }
}
