package com.superbia.block;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for Matter Compressor pending outputs and retry wiring. */
class CompressorProcessTest {
    @Test
    void blockedOutputKeepsProgressAndPendingOutputUntilSpaceReturns() {
        // 2559 progress + 64 input crosses 2560 once; the remainder stays at 63.
        CompressorProcess.State blocked = CompressorProcess.add(
                new CompressorProcess.State(2559, 0), 64, 2560);
        assertEquals(63, blocked.progress());
        assertEquals(1, blocked.pendingOutputs());
        assertEquals(2560, CompressorProcess.displayProgress(blocked, 2560),
                "the GUI must show a full bar while an output is pending");

        // No output space: the pending output remains, but accumulating input still works.
        CompressorProcess.State stillBlocked = CompressorProcess.add(blocked, 1, 2560);
        assertEquals(64, stillBlocked.progress());
        assertEquals(1, stillBlocked.pendingOutputs());

        // Once output space returns, the pending output is emitted and the remainder stays.
        CompressorProcess.State emitted = CompressorProcess.producedOne(stillBlocked);
        assertEquals(64, emitted.progress());
        assertEquals(0, emitted.pendingOutputs());
        assertEquals(64, CompressorProcess.displayProgress(emitted, 2560));
    }

    @Test
    void oneInsertionCanOweSeveralOutputsWhenTargetIsSmall() {
        CompressorProcess.State state = CompressorProcess.add(
                new CompressorProcess.State(0, 0), 64, 10);
        assertEquals(4, state.progress());
        assertEquals(6, state.pendingOutputs());

        for (int i = 0; i < 6; i++) {
            state = CompressorProcess.producedOne(state);
        }
        assertEquals(0, state.pendingOutputs());
        assertEquals(4, state.progress());
    }

    @Test
    void compressorTicksRetryPendingOutputsAndPersistThem() throws IOException {
        String be = Files.readString(
                        Path.of("src/main/java/com/superbia/block/PrideCompressorBlockEntity.java"),
                        StandardCharsets.UTF_8)
                .replaceAll("\\s+", "");
        assertTrue(be.contains("publicstaticvoidserverTick(Levellevel,BlockPospos,BlockStatestate,PrideCompressorBlockEntitybe)"));
        assertTrue(be.contains("if(be.pendingOutputs<=0){return;}"));
        assertTrue(be.contains("output.putLong(\"PendingOutputs\",pendingOutputs);"));
        assertTrue(be.contains("pendingOutputs=Math.max(0L,input.getLongOr(\"PendingOutputs\",0L));"));
        assertTrue(be.contains("privatebooleanflushPendingOutputs()"));
        assertFalse(be.contains("Math.min(target()-1L,progress+target())"),
                "the old lossy debt encoding must be gone");

        String block = Files.readString(
                        Path.of("src/main/java/com/superbia/block/PrideCompressorBlock.java"),
                        StandardCharsets.UTF_8)
                .replaceAll("\\s+", "");
        assertTrue(block.contains("PrideCompressorBlockEntity.serverTick(lvl,pos,st,compressor)"),
                "the compressor block must register a server ticker that flushes pending outputs");
        assertTrue(block.contains("if(level.isClientSide()){returnnull;}"),
                "only the server ticker should run pending-output emission");
    }
}
