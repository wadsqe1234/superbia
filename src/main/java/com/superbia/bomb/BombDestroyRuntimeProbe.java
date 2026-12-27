package com.superbia.bomb;

import com.superbia.DevFlags;
import com.superbia.ModBlocks;
import com.superbia.Superbia;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Development-only tick-driven integration-server smoke probe for the full destroy-blocks
 * detonation orchestration: real server ticks load the blast chunks through streaming chunk
 * tickets, the carver clears test blocks across multiple chunks, and finish releases every ticket.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BombDestroyRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bomb-destroy-probe");
    private static final BlockPos CENTER = new BlockPos(392, 300, 392);
    /** High above terrain: the sphere bottom is y=172, so no natural terrain is touched. */
    private static final int MAX_TICKS = 2400;
    private static final Map<BlockPos, BlockState> ORIGINALS = new LinkedHashMap<>();
    private static final List<BlockPos> INSIDE = new ArrayList<>();
    private static final BlockPos INSIDE_BOUNDARY = new BlockPos(512, 300, 392);
    private static final BlockPos OUTSIDE = new BlockPos(522, 300, 392);
    private static final BlockPos BEDROCK = new BlockPos(382, 300, 382);
    private static final BlockPos IMMUNE = new BlockPos(402, 300, 402);
    private static ServerLevel level;
    private static MinecraftServer server;
    private static long key;
    private static boolean active;
    private static int ticks;
    private static int passed;
    private static int peakChunks;
    private static int lastOwned;
    private static boolean sawOwned;
    private static boolean sawDecrease;
    private BombDestroyRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS || active || !ORIGINALS.isEmpty()) return;
        server = event.getServer();
        level = server.overworld();
        try {
            LOG.info("[destroy-probe] destroyBlocks detonation smoke begin at {}", CENTER);
            INSIDE.clear();
            INSIDE.add(new BlockPos(412, 300, 412));
            INSIDE.add(new BlockPos(452, 300, 352));
            INSIDE.add(new BlockPos(492, 300, 392));
            INSIDE.add(new BlockPos(392, 300, 312));
            INSIDE.add(new BlockPos(392, 300, 472));
            for (BlockPos pos : INSIDE) {
                place(pos, Blocks.STONE.defaultBlockState());
            }
            place(INSIDE_BOUNDARY, Blocks.STONE.defaultBlockState());
            place(OUTSIDE, Blocks.STONE.defaultBlockState());
            place(BEDROCK, Blocks.BEDROCK.defaultBlockState());
            place(IMMUNE, ModBlocks.SUPERBIA_BLOCK.get().defaultBlockState());

            key = NukeConstants.nextTicketKey();
            ChunkPos centerChunk = new ChunkPos(CENTER.getX() >> 4, CENTER.getZ() >> 4);
            boolean main = NukeTicketLedger.acquireMain(level, key, centerChunk,
                    NukeConstants.CHUNK_TICKET_RADIUS);
            if (!main) {
                throw new AssertionError("acquireMain failed for destroy probe");
            }
            passed = check(NukeTicketLedger.hasOwner(key)
                            && NukeTicketLedger.mainRefCount(centerChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1
                            && level.getBlockState(INSIDE.get(0)).is(Blocks.STONE)
                            && level.getBlockState(OUTSIDE).is(Blocks.STONE)
                            && level.getBlockState(BEDROCK).is(Blocks.BEDROCK)
                            && level.getBlockState(IMMUNE).is(ModBlocks.SUPERBIA_BLOCK.get()),
                    passed, "destroy-mode setup places clearable, protected and outside blocks and acquires the main ticket");

            NukeDetonationManager.start(level, CENTER.getX() + 0.5D, CENTER.getY() + 0.5D,
                    CENTER.getZ() + 0.5D, true, key);
            ticks = 0;
            peakChunks = 0;
            lastOwned = 0;
            sawOwned = false;
            sawDecrease = false;
            active = true;
        } catch (Throwable failure) {
            LOG.error("[destroy-probe] destroyBlocks smoke FAIL during setup after assertions={}", passed, failure);
            active = false;
            cleanup();
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!DevFlags.DEBUG_TOOLS || !active || event.getServer() != server) return;
        ticks++;
        int owned = NukeTicketLedger.ownedChunkCount(key);
        if (owned > peakChunks) {
            peakChunks = owned;
        }
        if (owned > 0) {
            sawOwned = true;
        }
        if (lastOwned > 0 && owned < lastOwned) {
            sawDecrease = true;
        }
        lastOwned = owned;
        if (!NukeTicketLedger.hasOwner(key)) {
            active = false;
            try {
                ChunkPos centerChunk = new ChunkPos(CENTER.getX() >> 4, CENTER.getZ() >> 4);
                passed = check(peakChunks > 0 && peakChunks <= NukeConstants.STREAM_WINDOW
                                && sawOwned && sawDecrease,
                        passed, "streaming chunk window is active, bounded by STREAM_WINDOW and releases claims as chunks complete");
                passed = check(!NukeTicketLedger.hasOwner(key)
                                && NukeTicketLedger.mainRefCount(centerChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0
                                && NukeTicketLedger.ownedChunkCount(key) == 0
                                && NukeTicketLedger.activeOwners() == 0,
                        passed, "destroy detonation completion releases the main and all streaming chunk tickets");
                boolean allInsideCleared = true;
                for (BlockPos pos : INSIDE) {
                    if (!level.getBlockState(pos).isAir()) {
                        allInsideCleared = false;
                        LOG.warn("[destroy-probe] inside position not cleared: {} -> {}",
                                pos, level.getBlockState(pos));
                    }
                }
                passed = check(allInsideCleared, passed,
                        "stone blocks across multiple chunks inside the blast radius are cleared");
                passed = check(level.getBlockState(INSIDE_BOUNDARY).isAir(), passed,
                        "stone at distance 120 inside the radius is cleared");
                passed = check(level.getBlockState(OUTSIDE).is(Blocks.STONE), passed,
                        "stone at distance 130 outside the radius is preserved");
                passed = check(level.getBlockState(BEDROCK).is(Blocks.BEDROCK)
                                && level.getBlockState(IMMUNE).is(ModBlocks.SUPERBIA_BLOCK.get()),
                        passed, "bedrock and immunity-tag blocks inside the blast radius are preserved");
                passed = check(NukeTicketLedger.chunkRefCount(new ChunkPos(30, 24)) == 0
                                && NukeTicketLedger.chunkRefCount(new ChunkPos(32, 24)) == 0,
                        passed, "sample streaming chunk tickets are fully released");
                LOG.info("[destroy-probe] destroyBlocks smoke PASS assertions={} ticks={} peakChunks={}",
                        passed, ticks, peakChunks);
            } catch (Throwable failure) {
                LOG.error("[destroy-probe] destroyBlocks smoke FAIL after assertions={} ticks={} peakChunks={}",
                        passed, ticks, peakChunks, failure);
            } finally {
                cleanup();
            }
        } else if (ticks >= MAX_TICKS) {
            active = false;
            LOG.error("[destroy-probe] destroyBlocks smoke TIMEOUT ticks={} owned={} peakChunks={} lastOwned={} hasOwner={}",
                    ticks, NukeTicketLedger.ownedChunkCount(key), peakChunks, lastOwned,
                    NukeTicketLedger.hasOwner(key));
            cleanup();
        }
    }

    private static void place(BlockPos pos, BlockState state) {
        ORIGINALS.putIfAbsent(pos, level.getBlockState(pos));
        level.setBlock(pos, state, 3);
    }

    private static void cleanup() {
        try {
            if (level != null) {
                for (Map.Entry<BlockPos, BlockState> entry : ORIGINALS.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), 3);
                }
                if (key != 0L) {
                    NukeTicketLedger.releaseOwner(level, key);
                }
            }
            LOG.info("[destroy-probe] destroyBlocks smoke cleanup complete (restored={})",
                    ORIGINALS.size());
        } catch (Throwable cleanupFailure) {
            LOG.error("[destroy-probe] destroyBlocks smoke cleanup FAILED", cleanupFailure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[destroy-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
