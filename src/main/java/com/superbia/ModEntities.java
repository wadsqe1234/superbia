package com.superbia;

import com.superbia.entity.BlackHole;
import com.superbia.entity.DarkMatterArrow;
import com.superbia.entity.EnergyDummy;
import com.superbia.entity.FallingAnnihilationBomb;
import com.superbia.entity.MirrorDummy;
import com.superbia.entity.SuperbiaArrow;
import com.superbia.entity.ThrownBlackhole;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line entity registry, migrated incrementally.
 * The target Entities register assigns the required registry ResourceKey to each builder.
 * Arrows, bomb entity and debug dummies remain on the upstream line until migrated.
 */
public final class ModEntities {
    private ModEntities() {}

    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Superbia.MODID);

    /** Snowball-like thrown mini black hole: on impact it expands into a BlackHole. */
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownBlackhole>> THROWN_BLACKHOLE =
            ENTITIES.registerEntityType("thrown_blackhole", ThrownBlackhole::new, MobCategory.MISC,
                    builder -> builder.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10));

    /** Expanded black hole: 5 seconds of gravity pull, then discarded. */
    public static final DeferredHolder<EntityType<?>, EntityType<BlackHole>> BLACK_HOLE =
            ENTITIES.registerEntityType("black_hole", BlackHole::new, MobCategory.MISC,
                    builder -> builder.sized(1.8F, 1.8F).clientTrackingRange(10).updateInterval(20).fireImmune());

    /** Dark-matter crossbow projectile: custom damage source, piercing and purple crit particle. */
    public static final DeferredHolder<EntityType<?>, EntityType<DarkMatterArrow>> DARK_MATTER_ARROW =
            ENTITIES.registerEntityType("dark_matter_arrow", DarkMatterArrow::new, MobCategory.MISC,
                    builder -> builder.sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(20));

    /** Pride bow projectile: charged base damage, enemy-only smash area, cold-steel crit particle. */
    public static final DeferredHolder<EntityType<?>, EntityType<SuperbiaArrow>> SUPERBIA_ARROW =
            ENTITIES.registerEntityType("superbia_arrow", SuperbiaArrow::new, MobCategory.MISC,
                    builder -> builder.sized(0.5F, 0.5F).clientTrackingRange(4).updateInterval(20));

    /** Falling annihilation bomb: registered type only until launch/client rendering are enabled. */
    public static final DeferredHolder<EntityType<?>, EntityType<FallingAnnihilationBomb>> ANNIHILATION_BOMB =
            ENTITIES.registerEntityType("annihilation_bomb", FallingAnnihilationBomb::new, MobCategory.MISC,
                    builder -> builder.sized(4.8F, 5.8F).clientTrackingRange(16).updateInterval(1).fireImmune());

    /** Development-only ForceKill structural test dummies; production builds leave these null. */
    public static final DeferredHolder<EntityType<?>, EntityType<MirrorDummy>> MIRROR_DUMMY;
    public static final DeferredHolder<EntityType<?>, EntityType<EnergyDummy>> ENERGY_DUMMY;

    static {
        if (DevFlags.DEBUG_TOOLS) {
            MIRROR_DUMMY = ENTITIES.registerEntityType("mirror_dummy", MirrorDummy::new, MobCategory.CREATURE,
                    builder -> builder.sized(0.9F, 1.4F));
            ENERGY_DUMMY = ENTITIES.registerEntityType("energy_dummy", EnergyDummy::new, MobCategory.CREATURE,
                    builder -> builder.sized(0.9F, 1.4F));
        } else {
            MIRROR_DUMMY = null;
            ENERGY_DUMMY = null;
        }
    }
}
