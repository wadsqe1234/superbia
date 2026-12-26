package com.superbia.bomb;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Owner-aware facade over target-26 chunk tickets. Physical tickets are shared by chunk/radius
 * because TicketStorage deduplicates by type+level; this ledger guarantees add-once/remove-last.
 * All methods are called on the server thread; synchronization also keeps the pure bookkeeping
 * safe if a future caller releases during server shutdown.
 */
public final class NukeTicketLedger {
    private static final SharedTicketLedger<MainKey> MAIN_CLAIMS = new SharedTicketLedger<>();
    private static final SharedTicketLedger<ChunkPos> CHUNK_CLAIMS = new SharedTicketLedger<>();
    private static final Map<Long, Owner> OWNERS = new LinkedHashMap<>();

    private NukeTicketLedger() {}

    public record MainKey(ChunkPos chunk, int radius) {}

    private static final class Owner {
        final MainKey main;
        final Set<ChunkPos> streamedChunks = new LinkedHashSet<>();

        Owner(MainKey main) {
            this.main = main;
        }
    }

    /** Registers one explosion owner and acquires its shared blast-center ticket. */
    public static synchronized boolean acquireMain(ServerLevel level, long owner, ChunkPos chunk, int radius) {
        if (radius < 0 || OWNERS.containsKey(owner)) {
            return false;
        }
        MainKey key = new MainKey(chunk, radius);
        boolean physicalAdd = MAIN_CLAIMS.acquire(key);
        if (physicalAdd) {
            level.getChunkSource().addTicketWithRadius(NukeTicketTypes.nuke(), chunk, radius);
        }
        OWNERS.put(owner, new Owner(key));
        return true;
    }

    /** Acquires one streaming-load chunk for an existing owner. */
    public static synchronized boolean acquireChunk(ServerLevel level, long owner, ChunkPos chunk) {
        Owner state = OWNERS.get(owner);
        if (state == null || !state.streamedChunks.add(chunk)) {
            return false;
        }
        if (CHUNK_CLAIMS.acquire(chunk)) {
            level.getChunkSource().addTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
        }
        return true;
    }

    /** Releases one streaming chunk claim; the physical ticket is removed only for the last owner. */
    public static synchronized boolean releaseChunk(ServerLevel level, long owner, ChunkPos chunk) {
        Owner state = OWNERS.get(owner);
        if (state == null || !state.streamedChunks.remove(chunk)) {
            return false;
        }
        if (CHUNK_CLAIMS.release(chunk)) {
            level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
        }
        return true;
    }

    /** Releases the owner's main ticket and any still-held streaming chunks. Returns owner claim count. */
    public static synchronized int releaseOwner(ServerLevel level, long owner) {
        Owner state = OWNERS.remove(owner);
        if (state == null) {
            return 0;
        }
        int released = 1;
        for (ChunkPos chunk : new ArrayList<>(state.streamedChunks)) {
            if (CHUNK_CLAIMS.release(chunk)) {
                level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
            }
            released++;
        }
        state.streamedChunks.clear();
        if (MAIN_CLAIMS.release(state.main)) {
            level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nuke(), state.main.chunk(), state.main.radius());
        }
        return released;
    }

    public static synchronized boolean hasOwner(long owner) {
        return OWNERS.containsKey(owner);
    }

    public static synchronized int ownedChunkCount(long owner) {
        Owner state = OWNERS.get(owner);
        return state == null ? 0 : state.streamedChunks.size();
    }

    public static synchronized int mainRefCount(ChunkPos chunk, int radius) {
        return MAIN_CLAIMS.count(new MainKey(chunk, radius));
    }

    public static synchronized int chunkRefCount(ChunkPos chunk) {
        return CHUNK_CLAIMS.count(chunk);
    }

    public static synchronized int activeOwners() {
        return OWNERS.size();
    }
}
