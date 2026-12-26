package com.superbia.combat;

import com.superbia.Superbia;
import com.superbia.mixin.LivingEntityAccessors;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** 强制击杀目标跟踪：维护原始血量、死亡计时与血量同步。 */
public final class ForceKillState {
    private ForceKillState() {}

    private static final Set<Entity> TRACKED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<Entity, Integer> LAST_DEATH_TIME = new IdentityHashMap<>();
    /** 单次跟踪最长维持 tick。 */
    private static final int MAX_TRACK_TICKS = 40;
    /** 跟踪到期 tick（server tickCount）。 */
    private static final Map<Entity, Integer> DEADLINE = new IdentityHashMap<>();
    private static final org.slf4j.Logger DIAG =
            org.slf4j.LoggerFactory.getLogger("superbia/diag");

    /** 开始跟踪。 */
    public static void track(Entity e) {
        if (e == null) {
            return;
        }
        TRACKED.add(e);
        var server = e.level() instanceof ServerLevel serverLevel ? serverLevel.getServer() : null;
        if (server != null) {
            DEADLINE.put(e, server.getTickCount() + MAX_TRACK_TICKS);
        }
        if (e instanceof LivingEntity le) {
            LAST_DEATH_TIME.put(le, le.deathTime);
        }
    }

    /** 结束跟踪。 */
    public static void untrack(Entity e) {
        if (e == null) {
            return;
        }
        TRACKED.remove(e);
        forget(e);
    }

    public static boolean isTracked(Entity e) {
        return TRACKED.contains(e);
    }

    private static void forget(Entity e) {
        LAST_DEATH_TIME.remove(e);
        DEADLINE.remove(e);
    }

    /** 原始血量压回 0；原版未推进 deathTime 时补一次 tickDeath。 */
    public static void maintain(Entity e) {
        if (!(e instanceof LivingEntity le)) {
            return;
        }
        if (RawState.health(le) > 0.0F) {
            le.setHealth(0.0F);
        }
        if (RawState.health(le) <= 0.0F && !RawState.removed(le)) {
            Integer last = LAST_DEATH_TIME.get(le);
            if (last == null || last == le.deathTime) {
                try {
                    ((LivingEntityAccessors) (Object) le).superbia$tickDeath();
                } catch (Throwable ignored) {
                }
            }
        }
        LAST_DEATH_TIME.put(le, le.deathTime);
    }

    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Tick {
        private Tick() {}

        @SubscribeEvent
        public static void onServerTick(ServerTickEvent.Post event) {
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
                float raw = RawState.health(p);
                if (p.getHealth() != raw) {
                    try {
                        p.connection.send(new ClientboundSetHealthPacket(
                                raw, p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel()));
                    } catch (Throwable ignored) {
                    }
                }
                if (p.tickCount % 20 == 0) {
                    float patched = p.getHealth();
                    boolean patchedDead = p.isDeadOrDying();
                    if (patched != raw || patchedDead != (raw <= 0.0F)) {
                        DIAG.info("[superbia] diag srv {} raw={} getHealth={} deadOrDying={} alive={} isRemoved={} "
                                        + "rawRemoved={} deathTime={} tracked={} guarded={} committed={}",
                                p.getGameProfile().name(), raw, patched, patchedDead, p.isAlive(),
                                p.isRemoved(), RawState.removed(p), p.deathTime,
                                TRACKED.contains(p),
                                com.superbia.event.SuperbiaSetGuard.isGuarded(p),
                                com.superbia.event.SuperbiaSetGuard.isDeathCommitted(p));
                    }
                }
            }

            if (TRACKED.isEmpty()) {
                return;
            }
            var it = TRACKED.iterator();
            while (it.hasNext()) {
                Entity e = it.next();
                if (e == null) {
                    it.remove();
                    continue;
                }
                boolean keep;
                if (e instanceof ServerPlayer sp) {
                    keep = sp.connection != null && sp.connection.player == sp;
                } else {
                    keep = !RawState.removed(e);
                }
                if (!keep) {
                    it.remove();
                    forget(e);
                    continue;
                }
                Integer deadline = DEADLINE.get(e);
                if (deadline != null && event.getServer().getTickCount() >= deadline) {
                    it.remove();
                    forget(e);
                    DIAG.info("[superbia] forcekill timeout untrack {}", e.getClass().getSimpleName());
                    continue;
                }
                maintain(e);
            }
        }
    }
}
