package com.superbia.combat;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * “最终解决手段”兜底：只有整套强杀与重试链全部失败后，才对非玩家 LivingEntity 执行实体移除。
 */
class FinalRemovalFallbackTest {
    private static final Path FORCE_KILL = Path.of("src/main/java/com/superbia/combat/ForceKill.java");

    private static String code() throws IOException {
        return Files.readString(FORCE_KILL, StandardCharsets.UTF_8)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\r\\n]*", "")
                .replaceAll("\\s+", "");
    }

    @Test
    void finalRemovalRunsOnlyAfterTheWholeRetryChainIsExhausted() throws IOException {
        String src = code();
        int maxLives = src.indexOf("if(used>MAX_LIVES){");
        int call = src.indexOf("finalRemoval(e);");
        assertTrue(maxLives >= 0, "MAX_LIVES branch missing");
        assertTrue(call > maxLives, "finalRemoval must be called inside the used > MAX_LIVES branch");
        assertEquals(1, count(src, "finalRemoval(e);"), "finalRemoval(e) must be invoked from exactly one place");
        assertTrue(src.contains("killAborted"), "existing retry-exhausted branch must stay");
    }

    @Test
    void finalRemovalIsLimitedToNonPlayerLivingEntities() throws IOException {
        String src = code();
        assertTrue(src.contains("if(!(einstanceofLivingEntityle)){return;}"),
                "finalRemoval must only handle LivingEntity");
        int playerCheck = src.indexOf("if(leinstanceofPlayer){");
        int virtualRemove = src.indexOf("le.remove(Entity.RemovalReason.KILLED);");
        int forcedRemove = src.indexOf("le.setRemoved(Entity.RemovalReason.KILLED);");
        assertTrue(playerCheck >= 0, "Player exclusion missing");
        assertTrue(virtualRemove > playerCheck, "Player exclusion must run before any removal call");
        assertTrue(forcedRemove > virtualRemove, "setRemoved fallback must run after virtual remove");
        assertFalse(src.contains(".discard("), "final removal must not rely on discard()");
    }

    @Test
    void finalRemovalTriesVirtualRemoveBeforeFinalSetRemoved() throws IOException {
        String src = code();
        assertTrue(src.contains("le.remove(Entity.RemovalReason.KILLED);"),
                "virtual remove(KILLED) must run first so mod cleanup hooks execute");
        assertTrue(src.contains("le.setRemoved(Entity.RemovalReason.KILLED);"),
                "final setRemoved(KILLED) must be the fallback for blocked remove overrides");
        assertTrue(src.contains("if(!FINAL_ATTEMPTED.add(le)){"),
                "final removal must be attempted at most once per target unless it succeeds");
        assertTrue(src.contains("ForceKillState.untrack(le);"),
                "final removal must clean ForceKillState tracking");
    }

    @Test
    void retryChainWaitsForTheRealThreeTickDelay() throws IOException {
        String src = code();
        assertFalse(src.contains("TickTask"),
                "server.schedule(new TickTask(now + 3)) runs immediately when the server has spare time");
        assertTrue(src.contains("PENDING_RETRIES.add(newPendingRetry(e,source,server.getTickCount()+3,used));"),
                "retries must be queued with an explicit due server tick");
        assertTrue(src.contains("if(retry.dueTick()<=tick){"),
                "the queue must only release entries whose due tick has been reached");
        assertTrue(src.contains("processRetries(event.getServer().getTickCount());"),
                "a real ServerTickEvent.Post listener must drive the retry queue");
    }

    @Test
    void finalRemovalSkipsTargetsWhoseOwnHealthIsAlreadyZero() throws IOException {
        String src = code();
        int ownZeroGuard = src.indexOf("if(le.getHealth()<=0.0F){");
        int firstRemove = src.indexOf("le.remove(Entity.RemovalReason.KILLED);");
        assertTrue(ownZeroGuard >= 0,
                "a target whose own getHealth() is already <=0 must not be force-removed");
        assertTrue(firstRemove > ownZeroGuard,
                "the getHealth() <=0 guard must run before any final removal call");
    }

    private static int count(String haystack, String needle) {
        int n = 0;
        int i = 0;
        while ((i = haystack.indexOf(needle, i)) >= 0) {
            n++;
            i += needle.length();
        }
        return n;
    }
}
