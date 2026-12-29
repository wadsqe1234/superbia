package com.superbia.event;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 傲慢盔甲在线守护玩家实体生命周期 Watchdog 的策略与源码结构验收（26.1.2 适配版）。 */
class GuardDetachWatchdogTest {
    private static final Path SRC = Path.of("src/main/java/com/superbia");
    private static final Path RES = Path.of("src/main/resources");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String code(Path path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\r\\n]*", "")
                .replaceAll("\\s+", "");
    }

    @Test
    void fixedWatchdogDefaultsMatchTheAgreedDesign() {
        assertEquals(3, GuardDetachPolicy.CONFIRM_TICKS);
        assertEquals(3, GuardDetachPolicy.MAX_RECOVERIES);
        assertEquals(100, GuardDetachPolicy.RECOVERY_WINDOW_TICKS);
    }

    @Test
    void candidatePolicyExcludesUnprotectedPlayersAndNormalTransitions() {
        assertTrue(GuardDetachPolicy.isCandidate(true, true, false, false));
        assertFalse(GuardDetachPolicy.isCandidate(false, true, false, false), "disconnected player");
        assertFalse(GuardDetachPolicy.isCandidate(true, false, false, false), "not guarded / breach / grace expired");
        assertFalse(GuardDetachPolicy.isCandidate(true, true, true, false), "death already committed");
        assertFalse(GuardDetachPolicy.isCandidate(true, true, false, true), "changing dimension / respawn transition");
    }

    @Test
    void suspectPolicyOnlyFlagsFatalRemovalOrMissingLookup() {
        assertTrue(GuardDetachPolicy.isSuspect(true, true, true));
        assertTrue(GuardDetachPolicy.isSuspect(true, true, false));
        assertTrue(GuardDetachPolicy.isSuspect(false, false, true));
        assertFalse(GuardDetachPolicy.isSuspect(true, false, true),
                "removed for a normal lifecycle reason (dimension / unload / logout) must pass through");
        assertFalse(GuardDetachPolicy.isSuspect(false, false, false));
    }

    @Test
    void recoveryBudgetResetsOnlyAfterWindowAndDisconnectsAtThreshold() {
        assertEquals(2, GuardDetachPolicy.recoveriesInWindow(2, 100, 200));
        assertEquals(0, GuardDetachPolicy.recoveriesInWindow(2, 100, 201));
        assertEquals(0, GuardDetachPolicy.recoveriesInWindow(0, 0, 1000));
        assertFalse(GuardDetachPolicy.shouldDisconnect(2));
        assertTrue(GuardDetachPolicy.shouldDisconnect(3));
        assertTrue(GuardDetachPolicy.shouldDisconnect(4));
    }

    @Test
    void watchdogUsesGlobalServerTickAndBothDetachmentSignals() throws IOException {
        String src = code(SRC.resolve("event/GuardDetachWatchdog.java"));
        assertTrue(src.contains("@EventBusSubscriber(modid=Superbia.MODID)"));
        assertTrue(src.contains("@SubscribeEvent(priority=EventPriority.LOWEST)"));
        assertTrue(src.contains("ServerTickEvent.Post"));
        assertTrue(src.contains("server.getPlayerList().getPlayers()"),
                "must iterate the global online player list (detached players stop receiving PlayerTickEvent)");
        assertTrue(src.contains("SuperbiaSetGuard.isGuarded(player)"));
        assertTrue(src.contains("SuperbiaSetGuard.isDeathCommitted(player)"));
        assertTrue(src.contains("player.isChangingDimension()"));
        assertTrue(src.contains("player.hasDisconnected()"));
        assertTrue(src.contains("player.isRemoved()"));
        assertTrue(src.contains("player.level().getEntity(id)!=player"),
                "26.1.2: ServerPlayer.level() is the ServerLevel; visible-index lookup by UUID only");
        assertTrue(src.contains("superbia$unsetRemoved()"));
        assertTrue(src.contains("superbia$knownUuids().remove(id)"));
        assertTrue(src.contains("addNewEntityWithoutEvent(player)"));
        assertFalse(src.contains("addNewEntity(player)"),
                "recovery must not post EntityJoinLevelEvent that another mod could cancel");
        assertTrue(src.contains("player.connection.disconnect(Component.literal("));
        assertTrue(src.contains("RecoveryResult.PARTIAL_STATE"));
        assertTrue(src.contains("returnRecoveryResult.PARTIAL_STATE;"),
                "partial registration state must fall back to clearing known UUID and disconnecting");
    }

    @Test
    void sectionProbeDoesNotExcludeThePlayerItself() throws IOException {
        String src = code(SRC.resolve("event/GuardDetachWatchdog.java"));
        assertTrue(src.contains("level.getEntitiesOfClass(Entity.class,player.getBoundingBox().inflate(1.0),e->e==player)"),
                "half-detached detection must query section storage through the typed overload (no except exclusion)");
        assertFalse(src.contains("level.getEntities(player,"),
                "Level#getEntities(except, bb, selector) excludes except=player, making the probe always empty");
    }

    @Test
    void vanillaAccessorMixinsAndRemovalHardeningAreRegistered() throws IOException {
        String json = read(RES.resolve("superbia.mixins.json"));
        assertTrue(json.contains("\"EntityAccessors\""), "Entity unsetRemoved invoker must be registered");
        assertTrue(json.contains("\"ServerLevelAccessors\""), "ServerLevel entityManager accessor must be registered");
        assertTrue(json.contains("\"PersistentEntitySectionManagerAccessor\""),
                "knownUuids accessor must be registered");

        String entity = read(SRC.resolve("mixin/EntityAccessors.java"));
        assertTrue(entity.contains("@Invoker(\"unsetRemoved\")"));
        String level = read(SRC.resolve("mixin/ServerLevelAccessors.java"));
        assertTrue(level.contains("@Accessor(\"entityManager\")"));
        String manager = read(SRC.resolve("mixin/PersistentEntitySectionManagerAccessor.java"));
        assertTrue(manager.contains("@Accessor(\"knownUuids\")"));

        String mixin = code(SRC.resolve("mixin/EntityRemovalMixin.java"));
        assertTrue(mixin.contains("@Inject(method=\"setRemoved\"") && mixin.contains("require=0"));
        assertTrue(mixin.contains("@Inject(method=\"remove\"") && mixin.contains("require=0"));
        assertTrue(mixin.contains("@Inject(method=\"discard\"") && mixin.contains("require=0"));
        assertTrue(mixin.contains("Entity.RemovalReason.KILLED"));
        assertTrue(mixin.contains("Entity.RemovalReason.DISCARDED"));
    }

    @Test
    void productionCodeNeverReferencesThirdPartyEraseApis() throws IOException {
        try (var stream = Files.walk(SRC)) {
            for (Path p : (Iterable<Path>) stream.filter(Files::isRegularFile).toList()) {
                if (!p.toString().endsWith(".java")) {
                    continue;
                }
                String text = read(p).toLowerCase(Locale.ROOT);
                for (String banned : new String[]{"rimulib", "erasure", "forcedespawn", "bulwark", "reaper", "wardapi", "eraseapi"}) {
                    assertFalse(text.contains(banned), "banned identifier '" + banned + "' in " + p);
                }
            }
        }
    }
}
