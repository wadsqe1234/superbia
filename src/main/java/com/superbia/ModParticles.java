package com.superbia;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 本模组自定义粒子。 */
public final class ModParticles {
    private ModParticles() {}

    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, Superbia.MODID);

    /** 傲慢之弓满弦暴击粒子的冷钢配色版本。 */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STEEL_CRIT =
            PARTICLES.register("steel_crit", () -> new SimpleParticleType(false));
}
