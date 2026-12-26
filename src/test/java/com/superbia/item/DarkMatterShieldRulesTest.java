package com.superbia.item;

import net.minecraft.world.item.component.BlocksAttacks;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure numeric contract of the data-driven target 26 dark-matter shield blocking policy. */
class DarkMatterShieldRulesTest {
    private static BlocksAttacks darkShieldPolicy() {
        return new BlocksAttacks(0.0F, 1.0F,
                List.of(new BlocksAttacks.DamageReduction(180.0F, Optional.empty(), 0.0F, 1.0F)),
                new BlocksAttacks.ItemDamageFunction(3.0F, 1.0F, 1.0F),
                Optional.empty(), Optional.empty(), Optional.empty());
    }

    @Test
    void zeroDelayAndFullAngleReductionBlockEveryDirection() {
        BlocksAttacks shield = darkShieldPolicy();
        assertEquals(0, shield.blockDelayTicks());
        BlocksAttacks.DamageReduction reduction = shield.damageReductions().getFirst();
        // Optional type empty means all damage types; source is intentionally not consulted.
        assertEquals(37.5F, reduction.resolve(null, 37.5F, 0.0D));
        assertEquals(37.5F, reduction.resolve(null, 37.5F, Math.PI / 2.0D));
        assertEquals(37.5F, reduction.resolve(null, 37.5F, Math.PI));
        assertEquals(0.0F, reduction.resolve(null, 37.5F, Math.PI + 0.001D));
    }

    @Test
    void resolutionClampsToIncomingDamage() {
        BlocksAttacks shield = darkShieldPolicy();
        assertEquals(37.5F, shield.resolveBlockedDamage(null, 37.5F, Math.PI));
        assertEquals(0.0F, shield.resolveBlockedDamage(null, 0.0F, Math.PI));
    }
}
