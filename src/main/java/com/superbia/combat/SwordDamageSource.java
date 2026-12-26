package com.superbia.combat;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/** 傲慢之剑的伤害来源：每次读取死亡信息时随机选择一条专属文案。 */
public final class SwordDamageSource extends DamageSource {
    private static final String[] MESSAGE_KEYS = {
            "death.attack.superbia_sword.cosmic_dust",
            "death.attack.superbia_sword.exiled",
            "death.attack.superbia_sword.pulverized"
    };

    public SwordDamageSource(Holder<DamageType> type, Entity attacker) {
        super(type, attacker);
        Objects.requireNonNull(attacker, "attacker");
    }

    @Override
    public Component getLocalizedDeathMessage(LivingEntity victim) {
        String key = MESSAGE_KEYS[ThreadLocalRandom.current().nextInt(MESSAGE_KEYS.length)];
        return Component.translatable(key, victim.getDisplayName(), getEntity().getDisplayName());
    }
}
