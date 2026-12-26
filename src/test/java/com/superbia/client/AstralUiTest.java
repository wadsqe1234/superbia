package com.superbia.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure colour-mixing contract used by target extraction-based terminal widgets. */
class AstralUiTest {
    @Test
    void endpointsAreOpaqueAndClampOutOfRangeFactors() {
        assertEquals(0xFFFF0000, AstralUi.mix(0xFF0000, 0x00FF00, 0.0F));
        assertEquals(0xFF00FF00, AstralUi.mix(0xFF0000, 0x00FF00, 1.0F));
        assertEquals(0xFFFF0000, AstralUi.mix(0xFF0000, 0x00FF00, -4.0F));
        assertEquals(0xFF00FF00, AstralUi.mix(0xFF0000, 0x00FF00, 4.0F));
    }

    @Test
    void channelsInterpolateIndependentlyAndIgnoreInputAlpha() {
        assertEquals(0xFF808040, AstralUi.mix(0x00FF00, 0xFF0080, 0.5F));
        assertEquals(0xFF808000, AstralUi.mix(0x00000000, 0xFFFF00, 0.5F));
        assertEquals(0xFF102030, AstralUi.mix(0x102030, 0x102030, 0.73F));
    }
}
