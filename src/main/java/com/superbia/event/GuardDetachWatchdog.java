package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.mixin.EntityAccessors;
import com.superbia.mixin.PersistentEntitySectionManagerAccessor;
import com.superbia.mixin.ServerLevelAccessors;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 傲慢盔甲守护的“在线玩家实体生命周期 Watchdog”。
 *
 * <p>现有反制覆盖伤害（LivingIncomingDamageEvent）、死亡（LivingDeathEvent）、逐 tick 回血与
 * Entity#setRemoved 拦截；但若第三方代码绕过 setRemoved，直接反射写 removalReason、调用
 * EntityInLevelCallback.onRemove 并把实体从 section / EntityLookup / tick 表 / 客户端追踪中抹掉，
 * 上述四层全部落空，且被摘除的玩家不会再收到 PlayerTickEvent。本 Watchdog 因此挂在全局
 * {@code ServerTickEvent.Post}（LOWEST）上，只读取原版通用结构：</p>
 * <ul>
 *   <li>遍历 {@code server.getPlayerList().getPlayers()}（在线玩家全局列表仍包含该实例）；</li>
 *   <li>只处理连接有效、{@code SuperbiaSetGuard.isGuarded} 且未提交死亡、未在换维度的玩家；</li>
 *   <li>异常信号同时检查 {@code isRemoved()/getRemovalReason()}（仅 KILLED/DISCARDED 视为致命）
 *       与 {@code player.level().getEntity(uuid) != player}（26.1.2 的 LevelEntityGetter 按 UUID
 *       只查 visible 索引）；连续 3 tick 才确认（去抖）；</li>
 *   <li>恢复：清 removalReason（原版 Entity#unsetRemoved，经 accessor）→ 索引还在则结束；
 *       否则先确认实体已不在 section 存储，再清原版 PersistentEntitySectionManager 的
 *       knownUuids 占用（防重加被拒），调用 entityManager.addNewEntityWithoutEvent(player)
 *       并补 onAddedToLevel()；原版对 always-ticking 的玩家会一次恢复 visible 索引、tick 表、
 *       区块追踪与 ServerLevel.players 成员关系；成功后发一次标准传送包做位置/客户端同步；</li>
 *   <li>半摘除态（实体仍在 section 存储但从可见索引丢失）不做有风险的重复登记：
 *       清 knownUuids 后直接安全断线；恢复失败同样在窗口内重试至阈值后断线，避免幽灵存档；</li>
 *   <li>只依赖原版 PlayerList / ServerLevel / Entity 结构；不出现任何第三方模组的
 *       modid、类名或 API。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class GuardDetachWatchdog {
    private GuardDetachWatchdog() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("superbia/guard");
    /** 仅服务端线程访问。 */
    private static final Map<UUID, WatchState> STATES = new HashMap<>();

    private static final class WatchState {
        int suspectStreak;
        int recoveries;
        int windowStartTick;
    }

    private enum RecoveryResult { RECOVERED, PARTIAL_STATE, FAILED }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onServerTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server == null || !server.isRunning()) {
            return;
        }
        int tick = server.getTickCount();
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            try {
                handlePlayer(player, tick, online);
            } catch (Throwable t) {
                LOG.warn("[superbia] guard watchdog: check failed for {}: {}", safeName(player), t.toString());
            }
        }
        STATES.keySet().removeIf(id -> !online.contains(id));
    }

    private static void handlePlayer(ServerPlayer player, int tick, Set<UUID> online) {
        UUID id = player.getUUID();
        online.add(id);
        boolean connected = player.connection != null && player.connection.player == player
                && !player.hasDisconnected();
        if (!GuardDetachPolicy.isCandidate(connected, SuperbiaSetGuard.isGuarded(player),
                SuperbiaSetGuard.isDeathCommitted(player), player.isChangingDimension())) {
            STATES.remove(id);
            return;
        }
        Entity.RemovalReason reason = player.getRemovalReason();
        boolean removed = player.isRemoved();
        boolean fatalReason = reason == Entity.RemovalReason.KILLED || reason == Entity.RemovalReason.DISCARDED;
        boolean lookupMissing = player.level().getEntity(id) != player;
        boolean suspect = GuardDetachPolicy.isSuspect(removed, fatalReason, lookupMissing);

        WatchState state = STATES.get(id);
        if (state == null) {
            state = new WatchState();
            STATES.put(id, state);
        }
        if (!suspect) {
            state.suspectStreak = 0;
            state.recoveries = GuardDetachPolicy.recoveriesInWindow(state.recoveries, state.windowStartTick, tick);
            return;
        }
        if (++state.suspectStreak < GuardDetachPolicy.CONFIRM_TICKS) {
            return;
        }
        state.suspectStreak = 0;
        state.recoveries = GuardDetachPolicy.recoveriesInWindow(state.recoveries, state.windowStartTick, tick);
        if (GuardDetachPolicy.shouldDisconnect(state.recoveries)) {
            disconnectAndClear(player, tick, "recovery budget exhausted");
            STATES.remove(id);
            return;
        }
        if (state.recoveries == 0) {
            state.windowStartTick = tick;
        }
        state.recoveries++;

        RecoveryResult result = recover(player);
        switch (result) {
            case RECOVERED -> LOG.info(
                    "[superbia] guard watchdog: recovered detached guarded player {} at tick {} (wasRemoved={}, reason={}, lookupMissing={}, recoveriesInWindow={})",
                    safeName(player), tick, removed, reason, lookupMissing, state.recoveries);
            case PARTIAL_STATE -> {
                disconnectAndClear(player, tick,
                        "entity still present in section storage; refusing to duplicate registration");
                STATES.remove(id);
            }
            case FAILED -> {
                LOG.warn(
                        "[superbia] guard watchdog: recovery failed for {} at tick {} (wasRemoved={}, reason={}, lookupMissing={}, recoveriesInWindow={})",
                        safeName(player), tick, removed, reason, lookupMissing, state.recoveries);
                if (GuardDetachPolicy.shouldDisconnect(state.recoveries)) {
                    disconnectAndClear(player, tick, "recovery failed repeatedly");
                    STATES.remove(id);
                }
            }
        }
    }

    private static RecoveryResult recover(ServerPlayer player) {
        UUID id = player.getUUID();
        ServerLevel level = player.level();
        try {
            ((EntityAccessors) (Object) player).superbia$unsetRemoved();
        } catch (Throwable t) {
            LOG.warn("[superbia] guard watchdog: unsetRemoved failed for {}: {}", safeName(player), t.toString());
            return RecoveryResult.FAILED;
        }
        if (level.getEntity(id) == player) {
            // 可见索引还在：只是 removalReason 被直写成了致命原因，清掉即可。
            return player.isRemoved() ? RecoveryResult.FAILED : RecoveryResult.RECOVERED;
        }
        boolean stillInSection;
        try {
            // 半摘除态探测：实体仍在 section 存储但从 visible 索引丢失。
            // 注意不能写成 level.getEntities(player, bbox, e -> e == player)：Level#getEntities 的
            // except 参数会把 player 本人排除掉，探测恒为空。这里用 typed 查询（走 entityManager 的
            // section 存储，不排除任何实体），让 PARTIAL_STATE 分支真正生效。
            stillInSection = !level.getEntitiesOfClass(Entity.class,
                    player.getBoundingBox().inflate(1.0), e -> e == player).isEmpty();
        } catch (Throwable t) {
            stillInSection = true;
            LOG.warn("[superbia] guard watchdog: section probe failed for {}: {}", safeName(player), t.toString());
        }
        if (stillInSection) {
            // 还在 section 存储但从可见索引丢失的半摘除态：直接重加可能造成重复登记，按约定清 UUID 后断线兜底。
            return RecoveryResult.PARTIAL_STATE;
        }
        clearKnownUuid(level, id);
        boolean added = false;
        try {
            added = ((ServerLevelAccessors) (Object) level).superbia$entityManager().addNewEntityWithoutEvent(player);
        } catch (Throwable t) {
            LOG.warn("[superbia] guard watchdog: addNewEntityWithoutEvent failed for {}: {}", safeName(player), t.toString());
        }
        if (added) {
            try {
                player.onAddedToLevel();
            } catch (Throwable ignored) {
                // 恢复尽力而为；失败由下面的校验兜底
            }
        }
        if (!player.isRemoved() && level.getEntity(id) == player) {
            // 原版 startTracking 会重发追踪/AddEntity 包；再发一次位置同步帮助客户端重建本地玩家实体。
            try {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            } catch (Throwable ignored) {
                // 位置同步失败不影响服务端恢复结果
            }
            return RecoveryResult.RECOVERED;
        }
        return RecoveryResult.FAILED;
    }

    private static void clearKnownUuid(ServerLevel level, UUID id) {
        try {
            ((PersistentEntitySectionManagerAccessor) (Object)
                    ((ServerLevelAccessors) (Object) level).superbia$entityManager()).superbia$knownUuids().remove(id);
        } catch (Throwable t) {
            LOG.warn("[superbia] guard watchdog: could not clear known UUID {} in {}: {}",
                    id, level.dimension().identifier(), t.toString());
        }
    }

    private static void disconnectAndClear(ServerPlayer player, int tick, String why) {
        clearKnownUuid(player.level(), player.getUUID());
        LOG.warn("[superbia] guard watchdog: disconnecting {} at tick {} to protect save state ({})",
                safeName(player), tick, why);
        try {
            player.connection.disconnect(Component.literal("§cSuperbia: 检测到异常实体移除，已断开以保护存档，请重新登录。"));
        } catch (Throwable t) {
            LOG.warn("[superbia] guard watchdog: disconnect failed for {}: {}", safeName(player), t.toString());
        }
    }

    private static String safeName(ServerPlayer player) {
        try {
            return player.getGameProfile().name();
        } catch (Throwable t) {
            return String.valueOf(player.getUUID());
        }
    }
}
