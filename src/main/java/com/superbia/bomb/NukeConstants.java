package com.superbia.bomb;

import net.minecraft.server.level.TicketType;

import java.util.Comparator;
import java.util.concurrent.atomic.AtomicLong;

/** 湮灭弹核爆的固定规格（第一阶段暂定值）。 */
public final class NukeConstants {
    private NukeConstants() {}

    /** 伤害球形半径（格）。 */
    public static final int DAMAGE_RADIUS = 128;
    /** 方块清除球形半径（格）。 */
    public static final int BLOCK_RADIUS = 128;
    /** 蘑菇云等特效自身半径（格）。 */
    public static final int VISUAL_RADIUS = 128;
    /** WARN 与镜头震动的作用半径（距爆心，格）。 */
    public static final int WARN_RADIUS = 160;
    /** 引爆演出通知给同维度玩家的半径（格）。 */
    public static final int OBSERVE_RADIUS = 256;
    /** 发射目标与发射者的最大水平距离（格）。 */
    public static final int LAUNCH_RANGE = 1000;
    /** 引信：从出现到落地爆炸的时长（tick）。 */
    public static final int FUSE_TICKS = 200;
    /** 分段伤害：段数、每段伤害、段间隔。 */
    public static final int DAMAGE_PULSES = 64;
    public static final float DAMAGE_PER_PULSE = 1000.0F;
    public static final int DAMAGE_PULSE_INTERVAL = 2;
    /** 伤害阶段持续的 tick 数：第一段在引爆当 tick 施加，最后一段在第 (段数-1)*间隔 tick。 */
    public static final int DAMAGE_DURATION_TICKS = (DAMAGE_PULSES - 1) * DAMAGE_PULSE_INTERVAL + 1;
    /** 主线程每 tick 用于批量清除区块的时间预算（纳秒）。 */
    public static final long BLOCK_TICK_BUDGET_NS = 30_000_000L;
    /** 流式加载窗口：同一时刻最多持有的待清除区块票据数（按单区块加载，不再一次性加载全部 17×17）。 */
    public static final int STREAM_WINDOW = 64;
    /** 爆心附近保持加载并允许实体 tick 的小范围区块票据半径。 */
    public static final int CHUNK_TICKET_RADIUS = 2;

    /** 爆心附近的常驻票据：无超时，按 detonation 的 ticketKey 区分，移除时配对。 */
    public static final TicketType<Long> TICKET = TicketType.create("superbia_nuke", Long::compare);
    /** 流式加载单个待清除区块的票据：不强制实体 tick，仅加载到可编辑状态。 */
    public static final TicketType<ChunkTicketKey> CHUNK_TICKET = TicketType.create("superbia_nuke_chunk",
            Comparator.comparingLong(ChunkTicketKey::chunk).thenComparingLong(ChunkTicketKey::owner));
    private static final AtomicLong NEXT_TICKET = new AtomicLong(System.currentTimeMillis());

    public static long nextTicketKey() {
        return NEXT_TICKET.incrementAndGet();
    }

    /** 流式区块票据的唯一键：同一 owner 的不同区块、不同 detonation 的同一区块互不冲突。 */
    public record ChunkTicketKey(long owner, long chunk) {}
}
