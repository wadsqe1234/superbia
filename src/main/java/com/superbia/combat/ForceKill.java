package com.superbia.combat;

import com.superbia.Superbia;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 强制击杀工具。
 *
 * <p>按目标的结构与血量数值行为选择处理方式：优先走常规伤害与死亡流程；
 * 对自定义血量实现，则在有界次数内尝试写入 0 值，最后按 tick 复查确认。</p>
 *
 * <p>安全约束：常规与结构/反射层只写 0 或更小，绝不加血，并尽量保留正常掉落与统计；
 * 只有全部强杀方式与重试链都失败后，才对非玩家生物执行“最终解决手段”（实体移除，
 * 不触发死亡流程、无掉落，见 {@link #finalRemoval(Entity)}）。</p>
 */
public final class ForceKill {
    private ForceKill() {}

    private static final Pattern NOT_HEALTH = Pattern.compile(
            "rot|yaw|pitch|speed|damage|progress|timer|cooldown|anger|absorption|knockback|height|width|scale|time|count|delay|range|radius|chance|rate|percent|ratio|level|xp|experience|food|saturation");
    private static final Pattern LOOKS_HEALTH = Pattern.compile("health|hp|life");

    /** 单次击杀允许的最大扣血轮数（防死循环）。 */
    private static final int MAX_DRAIN_ITERATIONS = 256;
    /** 复活重试的最大"命"数。 */
    private static final int MAX_LIVES = 8;

    private static final Map<Entity, Integer> LIVES =
            Collections.synchronizedMap(new IdentityHashMap<>());
    /** 已经尝试过“最终解决手段”的目标；弱引用，避免长期持有实体。 */
    private static final Set<Entity> FINAL_ATTEMPTED =
            Collections.newSetFromMap(new WeakHashMap<>());
    /**
     * 延迟补杀队列。不能用 {@code server.schedule(new TickTask(tick + 3, ...))} 表达“3 tick 后执行”：
     * 原版 {@code MinecraftServer.shouldRun(TickTask)} 在 {@code haveTime()} 为真时（服务器不卡时几乎总是）
     * 会立刻执行队列里的任务，导致所有重试在同一 tick 内连续跑完、实体根本没机会 tick
     * （自定义血量来不及在自身 tick 同步到 DATA_HEALTH_ID，会被误判为全部强杀失效）。
     * 这里改为由 {@link Tick#onServerTick} 按服务端 tick 计数检查到期后才执行。
     */
    private static final List<PendingRetry> PENDING_RETRIES = new ArrayList<>();

    private record Candidate(float original, Consumer<Float> set, String label) {}
    private record PendingRetry(Entity target, DamageSource source, int dueTick, int used) {}

    public static String kill(Entity target, DamageSource source) {
        if (target == null) {
            return "failed: no target";
        }
        Entity owner = resolveOwner(target);

        // 标记强杀目标，由 ForceKillState 每 tick 维护原始血量与死亡计时。
        ForceKillState.track(owner);

        // ---- 玩家目标：直接走死亡流程 ----
        if (owner instanceof net.minecraft.world.entity.player.Player p) {
            boolean lethal;
            try {
                VetoOverride.markKill(p);
                p.setHealth(0.0F);
                p.die(source);
            } catch (Throwable ignored) {
                // 走失败分支
            } finally {
                VetoOverride.unmarkKill(p);
            }
            lethal = isGone(p);
            if (!lethal) {
                // 没杀掉：结束强杀跟踪
                ForceKillState.untrack(p);
            }
            return lethal ? "player-lethal" : "failed: 死亡被拦截";
        }

        // ---- 生物：常规伤害 → 有界扣血 → 死亡 ----
        // 注意：这里**不能 early-return**。扣血被限流/被拦时，还要继续尝试结构层与 setter 层，
        // 否则自定义血量的目标会被误判为“硬免疫”。
        String drainInfo = "";
        if (owner instanceof LivingEntity le) {
            try {
                VetoOverride.markKill(le);
                try {
                    le.hurt(source, Float.MAX_VALUE);
                } catch (Throwable ignored) {
                    // drain 仍可继续
                }
                DrainResult drain = drainHealth(le);
                drainInfo = drain.summary();
                if (RawState.health(le) <= 0.0F) {
                    le.die(source);
                    finishDeath(le);
                }
                if (isGone(le)) {
                    return "lethal(hurt+" + drainInfo + "+die)";
                }
            } catch (Throwable ignored) {
                // 继续后续层
            } finally {
                VetoOverride.unmarkKill(owner);
            }
        } else {
            // 非生物（掉落物、下落方块、箭矢等）：没有"死亡"概念，试一次伤害即可，不排队重试
            try {
                owner.hurt(source, Float.MAX_VALUE);
                if (isGone(owner)) {
                    return "lethal(hurt only)";
                }
            } catch (Throwable ignored) {
                // 见下
            }
            ForceKillState.untrack(owner);
            return "n/a: 非 LivingEntity（无死亡概念，不做重试）";
        }

        // ---- 结构层：与血量同步的通道 ----
        List<Candidate> candidates = findCandidates(owner);
        for (Candidate c : candidates) {
            try {
                c.set().accept(0.0F);
            } catch (Throwable ignored) {
                continue;
            }
            boolean zeroed = owner instanceof LivingEntity living && RawState.health(living) <= 0.0F;
            if (isGone(owner) || zeroed) {
                // 通道已写 0：有些 Boss 需要下一 tick 才进入死亡流程，排队复查确认收尾
                scheduleRetry(owner, source);
                return "structural: " + c.label() + " (已排队复查)"
                        + (drainInfo.isEmpty() ? "" : " | drain:" + drainInfo);
            }
        }

        // ---- 结构层之后：按 setter 命名泛化尝试 ----
        String named = tryGenericSetters(owner);
        if (named != null) {
            scheduleRetry(owner, source);
            return "setter: " + named + " (已排队复查)";
        }

        scheduleRetry(owner, source);
        ForceKillState.untrack(owner);
        return "failed: 所有方式均未生效" + (drainInfo.isEmpty() ? "" : " | drain:" + drainInfo);
    }

    // ---------------------------------------------------------------- 扣血循环

    private record DrainResult(int iterations, float total, boolean aborted) {
        String summary() {
            return "drain[" + iterations + "次/" + String.format("%.1f", total) + "hp"
                    + (aborted ? ",中止" : "") + "]";
        }
    }

    /**
     * 有界扣血：处理"setHealth 被限速"的 Boss。
     * 每轮按当前步长扣血，实测真实扣量：扣量 < 步长说明被限流（自适应缩小步长），
     * 扣量为 0 说明到下限/硬免疫（立即中止，避免空转）。
     */
    private static DrainResult drainHealth(LivingEntity le) {
        float step = 30.0F;
        int iterations = 0;
        float total = 0.0F;
        while (iterations < MAX_DRAIN_ITERATIONS) {
            float before = RawState.health(le);
            if (before <= 0.0F) {
                break;
            }
            float want = Math.max(0.0F, before - step);
            le.setHealth(want);
            float after = RawState.health(le);
            float delta = before - after;
            if (delta <= 1.0E-4F) {
                return new DrainResult(iterations, total, true);   // 掉不下去
            }
            total += delta;
            iterations++;
            if (delta < step) {
                step = Math.max(delta, 1.0F);                      // 自适应：被限流就按实测扣量走
            }
        }
        return new DrainResult(iterations, total, RawState.health(le) > 0.0F);
    }

    /** 把死亡动画推到末尾：下一 tick 由原版走完收尾（掉落/经验正常）。 */
    private static void finishDeath(LivingEntity le) {
        try {
            if (!RawState.removed(le) && le.deathTime > 0 && le.deathTime < 19) {
                le.deathTime = 19;
            }
        } catch (Throwable ignored) {
            // 字段不可写就跳过
        }
    }

    // ---------------------------------------------------------------- 复活循环

    /** 3 tick 后复查：仍然活着且血量 >0 就再杀一次（假死复活型 Boss），最多 8 "命"。 */
    private static void scheduleRetry(Entity e, DamageSource source) {
        var server = e.level() instanceof ServerLevel serverLevel ? serverLevel.getServer() : null;
        if (server == null || RawState.removed(e)) {
            LIVES.remove(e);
            FINAL_ATTEMPTED.remove(e);
            return;
        }
        int used = LIVES.merge(e, 1, Integer::sum);
        if (used > MAX_LIVES) {
            LIVES.remove(e);
            org.slf4j.LoggerFactory.getLogger("superbia/combat")
                    .warn("[superbia] {} 连续 {} 次未死，判定为硬免疫（killAborted）",
                            e.getClass().getSimpleName(), MAX_LIVES);
            // 所有强杀方式与重试链都失败后的最终解决手段（仅非玩家 LivingEntity）。
            finalRemoval(e);
            return;
        }
        // 记录显式到期 tick，由 ServerTickEvent.Post 驱动；这才是真正的 3 tick 延迟。
        PENDING_RETRIES.add(new PendingRetry(e, source, server.getTickCount() + 3, used));
    }

    /** 真正按服务端 tick 计数延迟执行补杀（3 tick 一次），由服务端 tick 事件驱动。 */
    private static void processRetries(int tick) {
        if (PENDING_RETRIES.isEmpty()) {
            return;
        }
        List<PendingRetry> due = new ArrayList<>();
        var it = PENDING_RETRIES.iterator();
        while (it.hasNext()) {
            PendingRetry retry = it.next();
            if (retry.dueTick() <= tick) {
                it.remove();
                due.add(retry);
            }
        }
        for (PendingRetry retry : due) {
            runRetry(retry);
        }
    }

    private static void runRetry(PendingRetry retry) {
        Entity e = retry.target();
        DamageSource source = retry.source();
        int used = retry.used();
        var server = e.level() instanceof ServerLevel serverLevel ? serverLevel.getServer() : null;
        if (server == null || RawState.removed(e) || isGone(e)) {
            LIVES.remove(e);
            FINAL_ATTEMPTED.remove(e);
            return;
        }
        if (e instanceof LivingEntity le && RawState.health(le) <= 0.0F) {
            // 血量 0 但没死：补一次 die()
            try {
                VetoOverride.markKill(e);
                le.die(source);
                finishDeath(le);
            } finally {
                VetoOverride.unmarkKill(e);
            }
            if (isGone(le)) {
                LIVES.remove(e);
                FINAL_ATTEMPTED.remove(e);
                return;
            }
        }
        // 复活/自愈：再来一轮
        String again = kill(e, source);
        org.slf4j.LoggerFactory.getLogger("superbia/combat")
                .info("[superbia] 第 {} 次补杀 {} -> {}", used, e.getClass().getSimpleName(), again);
    }

    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Tick {
        private Tick() {}

        @SubscribeEvent
        public static void onServerTick(ServerTickEvent.Post event) {
            processRetries(event.getServer().getTickCount());
        }

        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event) {
            PENDING_RETRIES.clear();
            FINAL_ATTEMPTED.clear();
        }
    }

    /**
     * 最终解决手段：在 {@link #kill} 的常规伤害、有界扣血、结构层、泛化 setter 层以及
     * 整个重试链全部失败之后，对目标执行实体移除。
     *
     * <p>只对非玩家 {@link LivingEntity} 生效；任何 Player（包括未穿全套 Superbia 盔甲的）
     * 都不会走此路径，以免破坏玩家死亡/重生与傲慢盔甲交互。</p>
     *
     * <p>先调用虚 {@code remove(KILLED)}，让目标模组重写的清理逻辑（血条、小怪等）有机会执行；
     * 若被重写吞掉（实体仍未移除，例如活着时 remove 为空操作的 Boss），再调用
     * {@code final} 的 {@code setRemoved(KILLED)} 强制摘除。该路径不触发 {@code die()}/
     * {@code LivingDeathEvent}，没有掉落、经验、统计与死亡动画，仅作为兜底。</p>
     */
    private static void finalRemoval(Entity e) {
        if (!(e instanceof LivingEntity le)) {
            return;
        }
        if (le instanceof Player) {
            // 玩家不适用最终解决手段：保留原先放弃重试的行为。
            ForceKillState.untrack(le);
            return;
        }
        if (RawState.removed(le)) {
            ForceKillState.untrack(le);
            FINAL_ATTEMPTED.remove(le);
            return;
        }
        if (le.getHealth() <= 0.0F) {
            // 目标自身的血量视图已经是 0（例如自定义血量只在它自己的 tick 里同步到原版 DATA_HEALTH_ID）：
            // 说明强制扣血其实已经生效，只是它的死亡流程尚未跑完，不能当作“全部方式失效”而硬删，
            // 否则会跳过它正常的死亡动画/掉落。
            ForceKillState.untrack(le);
            FINAL_ATTEMPTED.remove(le);
            org.slf4j.LoggerFactory.getLogger("superbia/combat")
                    .info("[superbia] 最终解决手段：{} 自身血量已为 0，跳过实体移除，等待其正常死亡流程",
                            le.getClass().getSimpleName());
            return;
        }
        if (!FINAL_ATTEMPTED.add(le)) {
            // 同一目标已经尝试过最终移除且未被移除：不再重复硬删或刷日志。
            ForceKillState.untrack(le);
            return;
        }
        try {
            le.remove(Entity.RemovalReason.KILLED);
        } catch (Throwable ignored) {
            // 继续尝试 setRemoved
        }
        boolean removed = RawState.removed(le);
        if (!removed) {
            try {
                le.setRemoved(Entity.RemovalReason.KILLED);
            } catch (Throwable ignored) {
                // 下方日志会报告移除未生效
            }
            removed = RawState.removed(le);
        }
        ForceKillState.untrack(le);
        if (removed) {
            FINAL_ATTEMPTED.remove(le);
            org.slf4j.LoggerFactory.getLogger("superbia/combat")
                    .info("[superbia] 最终解决手段：已强制移除 {}（所有强杀方式均失效，无掉落/死亡流程）",
                            le.getClass().getSimpleName());
        } else {
            org.slf4j.LoggerFactory.getLogger("superbia/combat")
                    .warn("[superbia] 最终解决手段：{} 的实体移除被拦截，放弃重试",
                            le.getClass().getSimpleName());
        }
    }

    // ---------------------------------------------------------------- 工具

    public static Entity resolveOwner(Entity e) {
        if (e instanceof PartEntity<?> part && part.getParent() != null) {
            return part.getParent();
        }
        return e;
    }

    public static boolean isGone(Entity e) {
        return RawState.gone(e);
    }

    /** 收集"与血量同步的 float 通道"（结构优先 + 黑名单 + 精确镜像）。 */
    private static List<Candidate> findCandidates(Entity e) {
        List<Candidate> out = new ArrayList<>();
        float hp = e instanceof LivingEntity le ? RawState.health(le) : Float.NaN;
        float max = e instanceof LivingEntity le ? RawState.maxHealth(le) : Float.NaN;
        if (Float.isNaN(hp)) {
            return out;
        }
        for (var setter : e.getClass().getMethods()) {
            if (setter.getParameterCount() != 1 || setter.getParameterTypes()[0] != float.class) {
                continue;
            }
            String sn = setter.getName();
            if (!sn.startsWith("set") || sn.equals("setHealth") || sn.equals("setMaxHealth")
                    || sn.equals("setAbsorptionAmount")) {
                continue;
            }
            var getter = findGetter(e, "get" + sn.substring(3));
            if (getter == null) {
                continue;
            }
            String lower = (sn + " " + getter.getName()).toLowerCase();
            boolean looksHealth = LOOKS_HEALTH.matcher(lower).find();
            boolean blacklisted = NOT_HEALTH.matcher(lower).find();
            float v;
            try {
                v = (float) getter.invoke(e);
            } catch (Throwable ex) {
                continue;
            }
            boolean mirror = Math.abs(v - hp) < 0.51F;
            boolean bossLike = looksHealth && v > max;
            boolean accept = looksHealth ? (mirror || bossLike) : (mirror && !blacklisted);
            if (accept) {
                final var set = setter;
                out.add(new Candidate(v, value -> {
                    try {
                        set.invoke(e, value);
                    } catch (Throwable t) {
                        throw new RuntimeException(t);
                    }
                }, sn + "(0) [getter=" + v + "]"));
            }
        }
        return out;
    }

    private static java.lang.reflect.Method findGetter(Entity e, String name) {
        try {
            var m = e.getClass().getMethod(name);
            return m.getParameterCount() == 0 && m.getReturnType() == float.class ? m : null;
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    /**
     * 泛化尝试：遍历所有 set*Health / set*Hp / set*Life(float) 实例方法并逐个写 0。
     *
     * <p>注意必须“全都试一遍”而不是命中第一个就返回：同一个实体可能同时有多个
     * 名字像血量的 setter（例如动画血量），只写其中一个不会真正结算死亡。</p>
     *
     * <p>只接受“当前值”语义的 setter：
     * <ul>
     *   <li>名字命中 {@code max|min|base|bonus|regen|cap|scale|percent|ratio|multiplier|limit|temp|absorb}
     *       的视为上限/倍率/临时值，跳过；</li>
     *   <li>{@code net.minecraft.*} / {@code net.neoforged.*} 声明的方法不在本层处理，跳过。</li>
     * </ul>
     */
    private static final Pattern GENERIC_SETTER_BLOCKED = Pattern.compile(
            "max|min|base|bonus|regen|cap|scale|percent|ratio|multiplier|limit|temp|absorb");

    private static String tryGenericSetters(Entity e) {
        java.util.List<String> invoked = new java.util.ArrayList<>();
        for (java.lang.reflect.Method m : e.getClass().getMethods()) {
            if (m.getParameterCount() != 1 || m.getParameterTypes()[0] != float.class
                    || java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                continue;
            }
            String name = m.getName();
            String lower = name.toLowerCase(java.util.Locale.ROOT);
            if (!lower.startsWith("set") || lower.equals("sethealth")
                    || NOT_HEALTH.matcher(lower).find()
                    || GENERIC_SETTER_BLOCKED.matcher(lower).find()
                    || !(lower.contains("health") || lower.endsWith("hp")
                         || lower.endsWith("life"))) {
                continue;
            }
            String declaring = m.getDeclaringClass().getName();
            if (declaring.startsWith("net.minecraft.") || declaring.startsWith("net.neoforged.")) {
                continue;
            }
            try {
                m.setAccessible(true);
                m.invoke(e, 0.0F);
                invoked.add(name);
            } catch (Throwable ignored) {
                // 不可写的方法直接跳过
            }
        }
        return invoked.isEmpty() ? null : String.join(",", invoked) + "(0)";
    }

}
