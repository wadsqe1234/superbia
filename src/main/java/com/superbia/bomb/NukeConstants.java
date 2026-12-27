package com.superbia.bomb;

import net.minecraft.server.level.TicketType;

import java.util.concurrent.atomic.AtomicLong;

/** Annihilation-bomb specification, migrated to target 26 registered ticket types. */
public final class NukeConstants {
    private NukeConstants() {}

    /** Damage sphere radius in blocks. */
    public static final int DAMAGE_RADIUS = 128;
    /** Block clearing sphere radius in blocks. */
    public static final int BLOCK_RADIUS = 128;
    /** Mushroom-cloud/other effects radius in blocks. */
    public static final int VISUAL_RADIUS = 128;
    /** WARN/camera-shake notification radius from blast center. */
    public static final int WARN_RADIUS = 160;
    /** Detonation performance notification radius to players in the same dimension. */
    public static final int OBSERVE_RADIUS = 256;
    /** Maximum horizontal launch distance from the shooter. */
    public static final int LAUNCH_RANGE = 1000;
    /** Fuse from appearance to landing detonation (15 seconds). */
    public static final int FUSE_TICKS = 300;
    /** Segmented damage: pulse count, damage per pulse, interval. */
    public static final int DAMAGE_PULSES = 64;
    public static final float DAMAGE_PER_PULSE = 1000.0F;
    public static final int DAMAGE_PULSE_INTERVAL = 2;
    /** Duration: first pulse on detonation tick, last at (pulses-1)*interval. */
    public static final int DAMAGE_DURATION_TICKS = (DAMAGE_PULSES - 1) * DAMAGE_PULSE_INTERVAL + 1;
    /** Main-thread time budget per tick for streaming block clearing. */
    public static final long BLOCK_TICK_BUDGET_NS = 30_000_000L;
    /** Maximum number of streaming single-chunk ticket claims held at once. */
    public static final int STREAM_WINDOW = 64;
    /** Radius of the blast-center ticket that keeps chunks loaded and ticks entities. */
    public static final int CHUNK_TICKET_RADIUS = 2;

    private static final AtomicLong NEXT_TICKET = new AtomicLong(System.currentTimeMillis());

    /** Registered target type for the persistent-during-operation blast-center ticket. */
    public static TicketType ticket() {
        return NukeTicketTypes.nuke();
    }

    /** Registered target type for one streaming-loaded chunk without simulation. */
    public static TicketType chunkTicket() {
        return NukeTicketTypes.nukeChunk();
    }

    public static long nextTicketKey() {
        return NEXT_TICKET.incrementAndGet();
    }

    /** Legacy owner/chunk identity kept for upstream API compatibility; the target ticket ledgers key by ChunkPos. */
    public record ChunkTicketKey(long owner, long chunk) {}
}
