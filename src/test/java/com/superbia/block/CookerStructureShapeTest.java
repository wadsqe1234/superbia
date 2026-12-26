package com.superbia.block;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure geometry contract of the 3x3x3 nether-pressure-cooker multiblock. */
class CookerStructureShapeTest {
    @Test
    void shapeContainsTwentyNetherBrickSixArtificialBedrockAndOneCore() {
        int nether = 0;
        int bedrock = 0;
        int core = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    switch (CookerStructure.charAt(dx, dy, dz)) {
                        case 'N' -> nether++;
                        case 'B' -> bedrock++;
                        case 'C' -> core++;
                        default -> throw new AssertionError("unexpected shape char");
                    }
                }
            }
        }
        assertEquals(20, nether);
        assertEquals(6, bedrock);
        assertEquals(1, core);
        assertEquals('C', CookerStructure.charAt(0, 0, 0));
        assertEquals('B', CookerStructure.charAt(0, 1, 0));
        assertEquals('B', CookerStructure.charAt(0, -1, 0));
        assertEquals('N', CookerStructure.charAt(1, 1, 1));
        assertEquals('?', CookerStructure.charAt(2, 0, 0));
        assertEquals('?', CookerStructure.charAt(0, -2, 0));
    }

    @Test
    void sixPortsAreDistinctFaceCentresWithBedrockShapeChar() {
        Set<List<Integer>> seen = new HashSet<>();
        for (int[] p : CookerStructure.PORTS) {
            assertEquals(3, p.length);
            assertTrue(seen.add(List.of(p[0], p[1], p[2])));
            assertTrue(CookerStructure.isPort(p[0], p[1], p[2]));
            assertEquals('B', CookerStructure.charForPort(p[0], p[1], p[2]));
        }
        assertEquals(6, seen.size());
        assertFalse(CookerStructure.isPort(0, 0, 0));
        assertFalse(CookerStructure.isPort(1, 1, 0));
    }

    @Test
    void containmentAndCandidateCoreSearchCoverExactlyTheThreeCube() {
        BlockPos core = new BlockPos(10, 64, -20);
        assertTrue(CookerStructure.contains(core, core));
        assertTrue(CookerStructure.contains(core, core.offset(1, -1, 1)));
        assertTrue(CookerStructure.contains(core, core.offset(-1, 1, -1)));
        assertFalse(CookerStructure.contains(core, core.offset(2, 0, 0)));
        assertFalse(CookerStructure.contains(core, core.offset(0, -2, 0)));
        List<BlockPos> candidates = new ArrayList<>();
        CookerStructure.candidateCores(core).forEach(candidates::add);
        assertEquals(27, candidates.size());
        assertEquals(27, new HashSet<>(candidates).size());
        assertTrue(candidates.stream().allMatch(p -> Math.abs(p.getX() - core.getX()) <= 1
                && Math.abs(p.getY() - core.getY()) <= 1
                && Math.abs(p.getZ() - core.getZ()) <= 1));
    }
}
