package com.superbia.bomb;

import com.superbia.Superbia;
import com.superbia.combat.ModDamageTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 湮灭弹引爆的服务端调度：64 段范围伤害（含多部件实体的全部部件）、
 * 按区块批量球形清除、流式区块票据与爆心常驻票据的持有/释放。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class NukeDetonationManager {
    private NukeDetonationManager() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("superbia/nuke");
    /** 新目标自动发现的兜底时长；已入列目标仍会打完全部段数。 */
    private static final int DISCOVERY_SAFETY_TICKS = 1200;
    /** 不破坏方块模式下，自动发现新目标的时长。 */
    private static final int NO_DESTROY_DISCOVERY_TICKS = 200;

    private static final Map<MinecraftServer, List<Active>> ACTIVE = new HashMap<>();
    /** 被核爆锁定为攻击目标的实体 UUID → 拦截经验掉落的截止 tick（覆盖延迟结算经验的目标）。 */
    private static final Map<UUID, Integer> VICTIMS = new HashMap<>();
    private static final int VICTIM_XP_LOCK_TICKS = 1400;

    /** 引爆入口：由落地炸弹实体调用。 */
    public static void start(ServerLevel level, double x, double y, double z, boolean destroyBlocks, long ticketKey) {
        MinecraftServer server = level.getServer();
        long seed = level.getRandom().nextLong();
        Active det = new Active(level, x, y, z, destroyBlocks, ticketKey);
        ACTIVE.computeIfAbsent(server, k -> new ArrayList<>()).add(det);
        NukeDetonatePayload.sendToObservers(level, x, y, z, seed);
        LOGGER.info("[superbia/nuke] start dim={} pos=({}, {}, {}) destroyBlocks={}",
                level.dimension().location(), fmt(x), y, fmt(z), destroyBlocks);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        VICTIMS.entrySet().removeIf(e -> e.getValue() <= now);
        List<Active> list = ACTIVE.get(server);
        if (list == null || list.isEmpty()) {
            return;
        }
        Iterator<Active> it = list.iterator();
        while (it.hasNext()) {
            Active det = it.next();
            tick(det);
            if (det.finished) {
                finish(det);
                it.remove();
            }
        }
        if (list.isEmpty()) {
            ACTIVE.remove(server);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE.remove(event.getServer());
        VICTIMS.clear();
    }

    /** 被湮灭伤害击杀的非玩家生物不掉落任何物品。 */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (ModDamageTypes.isAnnihilation(event.getSource()) && !(event.getEntity() instanceof Player)) {
            event.getDrops().clear();
        }
    }

    /** 被核爆锁定的非玩家生物不掉落经验。 */
    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (!(event.getEntity() instanceof Player) && VICTIMS.containsKey(event.getEntity().getUUID())) {
            event.setDroppedExperience(0);
        }
    }

    private static void tick(Active det) {
        det.ticksAlive++;
        if (det.destroyBlocks) {
            workBlocks(det);
        }
        workDamage(det);
        if (!det.discoveryClosed) {
            boolean close = det.destroyBlocks
                    ? det.blocksDone()
                    : det.ticksAlive >= NO_DESTROY_DISCOVERY_TICKS;
            if (!close && det.ticksAlive >= DISCOVERY_SAFETY_TICKS) {
                close = true;
            }
            if (close) {
                discoverTargets(det);
                det.discoveryClosed = true;
            }
        }
        // 目标发现已关闭且最后一段伤害结算完：立即通知客户端结束高温滤镜，不必等方块清除收尾。
        if (!det.damageEndSent && det.discoveryClosed && det.targets.isEmpty()) {
            det.damageEndSent = true;
            NukeDamageEndPayload.sendToObservers(det.level, det.cx, det.cy, det.cz);
            LOGGER.info("[superbia/nuke] damage-end pos=({}, {}, {}) tick={} targets={}",
                    fmt(det.cx), det.cy, fmt(det.cz), det.ticksAlive, det.targetsScheduled);
        }
        det.finished = det.blocksDone() && det.discoveryClosed && det.targets.isEmpty();
    }

    private static void finish(Active det) {
        // 释放可能残留的流式区块票据与爆心常驻票据。
        for (Map.Entry<ChunkPos, NukeConstants.ChunkTicketKey> entry : det.heldTickets.entrySet()) {
            det.level.getChunkSource().removeRegionTicket(NukeConstants.CHUNK_TICKET, entry.getKey(), 0,
                    entry.getValue(), false);
        }
        det.heldTickets.clear();
        det.level.getChunkSource().removeRegionTicket(NukeConstants.TICKET, det.ticketChunk,
                NukeConstants.CHUNK_TICKET_RADIUS, det.ticketKey, true);
        det.targets.clear();
        LOGGER.info("[superbia/nuke] finish pos=({}, {}, {}) ticks={} blocksRemoved={} targets={} chunks={} workMs={} worstTickMs={}",
                fmt(det.cx), det.cy, fmt(det.cz), det.ticksAlive, det.blocksRemoved, det.targetsScheduled,
                det.chunksProcessed, det.blockWorkNs / 1_000_000L, det.worstBlockTickNs / 1_000_000L);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    // ── 分段伤害 ──────────────────────────────────────────────────────────

    private static void workDamage(Active det) {
        if (!det.discoveryClosed) {
            discoverTargets(det);
        }
        if (det.targets.isEmpty()) {
            return;
        }
        var source = ModDamageTypes.annihilation(det.level);
        Iterator<Map.Entry<LivingEntity, Target>> it = det.targets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Target> entry = it.next();
            LivingEntity living = entry.getKey();
            Target target = entry.getValue();
            if (living.isRemoved() || living.isDeadOrDying() || living.level() != det.level) {
                it.remove();
                continue;
            }
            if (target.delay > 0) {
                target.delay--;
                continue;
            }
            if (target.pulsesDone >= NukeConstants.DAMAGE_PULSES) {
                it.remove();
                continue;
            }
            applyPulse(living, source, NukeConstants.DAMAGE_PER_PULSE);
            target.pulsesDone++;
            if (target.pulsesDone >= NukeConstants.DAMAGE_PULSES) {
                it.remove();
            } else {
                target.delay = Math.max(0, NukeConstants.DAMAGE_PULSE_INTERVAL - 1);
            }
        }
    }

    private static void discoverTargets(Active det) {
        double r = NukeConstants.DAMAGE_RADIUS;
        AABB box = new AABB(det.cx - r, det.cy - r, det.cz - r, det.cx + r, det.cy + r, det.cz + r);
        List<Entity> found = det.level.getEntities((Entity) null, box,
                e -> e != null && !e.isRemoved() && (e instanceof LivingEntity || e instanceof PartEntity<?>));
        for (Entity entity : found) {
            LivingEntity living = null;
            if (entity instanceof LivingEntity le) {
                living = le;
            } else if (entity instanceof PartEntity<?> part && part.getParent() instanceof LivingEntity parent) {
                living = parent;
            }
            if (living == null || det.targets.containsKey(living) || living.isRemoved()) {
                continue;
            }
            if (!isWithinBlast(living, det.cx, det.cy, det.cz, r)) {
                continue;
            }
            det.targets.put(living, new Target());
            det.targetsScheduled++;
            if (det.level.getServer() != null) {
                VICTIMS.put(living.getUUID(), det.level.getServer().getTickCount() + VICTIM_XP_LOCK_TICKS);
            }
            // 被核爆击杀的非玩家目标不产生经验；玩家保留正常的死亡规则。
            if (!(living instanceof Player)) {
                living.skipDropExperience();
            }
        }
    }

    /** 多部件实体：任一部件的坐标在球内即视为目标；命中时对所有部件依次施加同一段伤害。 */
    private static boolean isWithinBlast(LivingEntity living, double cx, double cy, double cz, double r) {
        if (inside(living.getX(), living.getY(), living.getZ(), cx, cy, cz, r)) {
            return true;
        }
        if (living.isMultipartEntity()) {
            PartEntity<?>[] parts = living.getParts();
            if (parts != null) {
                for (PartEntity<?> part : parts) {
                    if (part != null && inside(part.getX(), part.getY(), part.getZ(), cx, cy, cz, r)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean inside(double x, double y, double z, double cx, double cy, double cz, double r) {
        double dx = x - cx;
        double dy = y - cy;
        double dz = z - cz;
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    private static void applyPulse(LivingEntity living, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (living.isMultipartEntity()) {
            PartEntity<?>[] parts = living.getParts();
            if (parts != null && parts.length > 0) {
                for (PartEntity<?> part : parts) {
                    if (part != null && !part.isRemoved()) {
                        part.hurt(source, amount);
                    }
                }
                return;
            }
        }
        living.hurt(source, amount);
    }

    // ── 流式票据 + 按区块分帧批量清除 ─────────────────────────────────────

    private static void workBlocks(Active det) {
        if (!det.destroyBlocks) {
            return;
        }
        long tickStart = System.nanoTime();
        long deadline = tickStart + NukeConstants.BLOCK_TICK_BUDGET_NS;
        refillTickets(det);
        boolean processedAny = false;
        Iterator<Map.Entry<ChunkPos, NukeConstants.ChunkTicketKey>> it = det.heldTickets.entrySet().iterator();
        while (it.hasNext()) {
            if (processedAny && System.nanoTime() >= deadline) {
                break;
            }
            Map.Entry<ChunkPos, NukeConstants.ChunkTicketKey> entry = it.next();
            ChunkPos cp = entry.getKey();
            LevelChunk chunk = det.level.getChunkSource().getChunkNow(cp.x, cp.z);
            if (chunk == null) {
                continue;
            }
            it.remove();
            int removed = NukeChunkCarver.clearChunk(det.level, chunk, det.cx, det.cy, det.cz,
                    NukeConstants.BLOCK_RADIUS);
            det.blocksRemoved += removed;
            det.chunksProcessed++;
            det.level.getChunkSource().removeRegionTicket(NukeConstants.CHUNK_TICKET, cp, 0, entry.getValue(), false);
            processedAny = true;
        }
        // 迭代结束后再补票据，避免在迭代 heldTickets 时结构性修改导致 ConcurrentModificationException。
        refillTickets(det);
        long took = System.nanoTime() - tickStart;
        det.blockWorkNs += took;
        if (took > det.worstBlockTickNs) {
            det.worstBlockTickNs = took;
        }
    }

    private static void refillTickets(Active det) {
        while (det.heldTickets.size() < NukeConstants.STREAM_WINDOW
                && det.nextChunkTicket < det.chunks.size()) {
            ChunkPos cp = det.chunks.get(det.nextChunkTicket++);
            NukeConstants.ChunkTicketKey key = new NukeConstants.ChunkTicketKey(det.ticketKey, cp.toLong());
            det.level.getChunkSource().addRegionTicket(NukeConstants.CHUNK_TICKET, cp, 0, key, false);
            det.heldTickets.put(cp, key);
        }
    }

    private static final class Target {
        int pulsesDone;
        int delay;
    }

    private static final class Active {
        final ServerLevel level;
        final double cx, cy, cz;
        final boolean destroyBlocks;
        final long ticketKey;
        final ChunkPos ticketChunk;
        final List<ChunkPos> chunks = new ArrayList<>();
        /** 已申请票据、尚未完成处理的区块（按由近到远顺序）。 */
        final LinkedHashMap<ChunkPos, NukeConstants.ChunkTicketKey> heldTickets = new LinkedHashMap<>();
        final IdentityHashMap<LivingEntity, Target> targets = new IdentityHashMap<>();
        int nextChunkTicket;
        int ticksAlive;
        long blocksRemoved;
        int targetsScheduled;
        int chunksProcessed;
        long blockWorkNs;
        long worstBlockTickNs;
        boolean discoveryClosed;
        boolean damageEndSent;
        boolean finished;

        Active(ServerLevel level, double cx, double cy, double cz, boolean destroyBlocks, long ticketKey) {
            this.level = level;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.destroyBlocks = destroyBlocks;
            this.ticketKey = ticketKey;
            this.ticketChunk = new ChunkPos(Mth.floor(cx) >> 4, Mth.floor(cz) >> 4);
            if (!destroyBlocks) {
                return;
            }
            double r = NukeConstants.BLOCK_RADIUS;
            double r2 = r * r;
            int minCx = Mth.floor(cx - r) >> 4;
            int maxCx = Mth.floor(cx + r) >> 4;
            int minCz = Mth.floor(cz - r) >> 4;
            int maxCz = Mth.floor(cz + r) >> 4;
            for (int x = minCx; x <= maxCx; x++) {
                for (int z = minCz; z <= maxCz; z++) {
                    double nx = Math.max(x * 16.0D, Math.min(cx, x * 16.0D + 16.0D));
                    double nz = Math.max(z * 16.0D, Math.min(cz, z * 16.0D + 16.0D));
                    double dx = nx - cx;
                    double dz = nz - cz;
                    if (dx * dx + dz * dz <= r2) {
                        this.chunks.add(new ChunkPos(x, z));
                    }
                }
            }
            this.chunks.sort(Comparator.comparingDouble(cp ->
                    Math.pow(cp.getMinBlockX() + 8.0D - cx, 2) + Math.pow(cp.getMinBlockZ() + 8.0D - cz, 2)));
        }

        boolean blocksDone() {
            return !destroyBlocks || (nextChunkTicket >= chunks.size() && heldTickets.isEmpty());
        }
    }
}
