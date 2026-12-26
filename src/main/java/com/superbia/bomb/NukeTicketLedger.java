package com.superbia.bomb;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Owner-aware facade over target-26 chunk tickets. Physical tickets are shared by chunk/radius
 * because TicketStorage deduplicates by type+level; OwnedSharedClaims guarantees add-once/remove-last.
 * Actual ServerChunkCache calls are made on the server thread.
 */
public final class NukeTicketLedger {
    private static final OwnedSharedClaims<Long, MainKey> MAIN_CLAIMS = new OwnedSharedClaims<>();
    private static final OwnedSharedClaims<Long, ChunkPos> CHUNK_CLAIMS = new OwnedSharedClaims<>();

    private NukeTicketLedger() {}

    public record MainKey(ChunkPos chunk, int radius) {}

    /** Registers one explosion owner (one main claim) and acquires its shared blast-center ticket. */
    public static synchronized boolean acquireMain(ServerLevel level, long owner, ChunkPos chunk, int radius) {
        if (radius < 0 || MAIN_CLAIMS.ownedKeyCount(owner) > 0) {
            return false;
        }
        MainKey key = new MainKey(chunk, radius);
        OwnedSharedClaims.Acquired acquired = MAIN_CLAIMS.acquire(owner, key);
        if (!acquired.registered()) {
            return false;
        }
        if (acquired.physicalAdd()) {
            level.getChunkSource().addTicketWithRadius(NukeTicketTypes.nuke(), chunk, radius);
        }
        return true;
    }

    /** Acquires one streaming-load chunk for an existing owner. */
    public static synchronized boolean acquireChunk(ServerLevel level, long owner, ChunkPos chunk) {
        if (MAIN_CLAIMS.ownedKeyCount(owner) == 0) {
            return false;
        }
        OwnedSharedClaims.Acquired acquired = CHUNK_CLAIMS.acquire(owner, chunk);
        if (!acquired.registered()) {
            return false;
        }
        if (acquired.physicalAdd()) {
            level.getChunkSource().addTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
        }
        return true;
    }

    /** Releases one streaming chunk claim; the physical ticket is removed only for the last owner. */
    public static synchronized boolean releaseChunk(ServerLevel level, long owner, ChunkPos chunk) {
        OwnedSharedClaims.Released released = CHUNK_CLAIMS.release(owner, chunk);
        if (released.physicalRemove()) {
            level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
        }
        return released.released();
    }

    /** Releases the owner's main ticket and any still-held streaming chunks. Returns owner claim count. */
    public static synchronized int releaseOwner(ServerLevel level, long owner) {
        OwnedSharedClaims.OwnerRelease<MainKey> main = MAIN_CLAIMS.releaseOwner(owner);
        OwnedSharedClaims.OwnerRelease<ChunkPos> chunks = CHUNK_CLAIMS.releaseOwner(owner);
        for (MainKey key : main.physicalRemovals()) {
            level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nuke(), key.chunk(), key.radius());
        }
        for (ChunkPos chunk : chunks.physicalRemovals()) {
            level.getChunkSource().removeTicketWithRadius(NukeTicketTypes.nukeChunk(), chunk, 0);
        }
        return main.releasedCount() + chunks.releasedCount();
    }

    public static synchronized boolean hasOwner(long owner) {
        return MAIN_CLAIMS.ownedKeyCount(owner) > 0;
    }

    public static synchronized int ownedChunkCount(long owner) {
        return CHUNK_CLAIMS.ownedKeyCount(owner);
    }

    public static synchronized int mainRefCount(ChunkPos chunk, int radius) {
        return MAIN_CLAIMS.refCount(new MainKey(chunk, radius));
    }

    public static synchronized int chunkRefCount(ChunkPos chunk) {
        return CHUNK_CLAIMS.refCount(chunk);
    }

    public static synchronized int activeOwners() {
        return MAIN_CLAIMS.activeOwners();
    }
}
