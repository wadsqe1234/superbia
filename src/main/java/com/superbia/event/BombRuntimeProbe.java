package com.superbia.event;

import com.superbia.DevFlags;
import com.superbia.ModEntities;
import com.superbia.Superbia;
import com.superbia.bomb.NukeConstants;
import com.superbia.bomb.NukeDetonationManager;
import com.superbia.bomb.NukeTicketLedger;
import com.superbia.entity.FallingAnnihilationBomb;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the annihilation-bomb server chain:
 * ticket ownership/refcounts, the falling entity fuse and handoff, and a no-destroy detonation
 * lifecycle against a dummy living target. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BombRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bomb-probe");
    private BombRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        BlockPos center = new BlockPos(360, 200, 360);
        ChunkPos detChunk = ChunkPos.containing(center);
        ChunkPos otherChunk = new ChunkPos(detChunk.x() + 2, detChunk.z() + 2);
        int passed = 0;
        long ownerA = NukeConstants.nextTicketKey();
        long ownerB = NukeConstants.nextTicketKey();
        long detKey = NukeConstants.nextTicketKey();
        long earlyKey = NukeConstants.nextTicketKey();
        int baseOwners = NukeTicketLedger.activeOwners();
        Chicken target = null;
        FallingAnnihilationBomb bomb = null;
        FallingAnnihilationBomb earlyBomb = null;
        boolean visibilityNudged = false;
        try {
            LOG.info("[bomb-probe] bomb smoke begin at {}", center);
            boolean acqA = NukeTicketLedger.acquireMain(level, ownerA, detChunk,
                    NukeConstants.CHUNK_TICKET_RADIUS);
            passed = check(acqA && NukeTicketLedger.hasOwner(ownerA)
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1,
                    passed, "acquireMain registers first owner and shared blast ticket");

            boolean duplicate = NukeTicketLedger.acquireMain(level, ownerA, otherChunk, 0);
            passed = check(!duplicate && NukeTicketLedger.ownedChunkCount(ownerA) == 0
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1
                            && NukeTicketLedger.mainRefCount(otherChunk, 0) == 0,
                    passed, "duplicate main claim for the same owner is rejected");

            boolean acqB = NukeTicketLedger.acquireMain(level, ownerB, detChunk,
                    NukeConstants.CHUNK_TICKET_RADIUS);
            passed = check(acqB && NukeTicketLedger.activeOwners() == baseOwners + 2
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 2,
                    passed, "second owner shares the same main ticket key");

            boolean chunkA = NukeTicketLedger.acquireChunk(level, ownerA, otherChunk);
            boolean chunkB = NukeTicketLedger.acquireChunk(level, ownerB, otherChunk);
            passed = check(chunkA && chunkB && NukeTicketLedger.ownedChunkCount(ownerA) == 1
                            && NukeTicketLedger.ownedChunkCount(ownerB) == 1
                            && NukeTicketLedger.chunkRefCount(otherChunk) == 2,
                    passed, "streaming chunk claim is shared by two owners");

            long noMainOwner = NukeConstants.nextTicketKey();
            boolean rejectedChunk = NukeTicketLedger.acquireChunk(level, noMainOwner, otherChunk);
            passed = check(!rejectedChunk && !NukeTicketLedger.hasOwner(noMainOwner)
                            && NukeTicketLedger.chunkRefCount(otherChunk) == 2,
                    passed, "streaming chunk claim requires an existing main claim");

            boolean releasedChunk = NukeTicketLedger.releaseChunk(level, ownerA, otherChunk);
            boolean releasedAgain = NukeTicketLedger.releaseChunk(level, ownerA, otherChunk);
            passed = check(releasedChunk && !releasedAgain
                            && NukeTicketLedger.chunkRefCount(otherChunk) == 1
                            && NukeTicketLedger.ownedChunkCount(ownerA) == 0
                            && NukeTicketLedger.hasOwner(ownerA),
                    passed, "releaseChunk drops one owner and keeps the shared ticket alive");

            int ownerBReleased = NukeTicketLedger.releaseOwner(level, ownerB);
            passed = check(ownerBReleased == 2 && !NukeTicketLedger.hasOwner(ownerB)
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1
                            && NukeTicketLedger.chunkRefCount(otherChunk) == 0,
                    passed, "releaseOwner removes every claim of the second owner only");

            int ownerAReleased = NukeTicketLedger.releaseOwner(level, ownerA);
            passed = check(ownerAReleased == 1 && !NukeTicketLedger.hasOwner(ownerA)
                            && NukeTicketLedger.activeOwners() == baseOwners
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0,
                    passed, "releaseOwner removes the last shared main ticket");

            // Headless dedicated server has no entity-ticking players around the remote probe chunk.
            nudgeChunkVisibility(level, detChunk, FullChunkStatus.ENTITY_TICKING);
            visibilityNudged = true;
            target = new Chicken(EntityType.CHICKEN, level);
            target.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
            boolean targetAdded = level.addFreshEntity(target);
            boolean main = NukeTicketLedger.acquireMain(level, detKey, detChunk,
                    NukeConstants.CHUNK_TICKET_RADIUS);
            if (!targetAdded || !main) {
                throw new AssertionError("probe setup failed: targetAdded=" + targetAdded + " main=" + main);
            }

            bomb = new FallingAnnihilationBomb(ModEntities.ANNIHILATION_BOMB.get(), level,
                    center.getX() + 0.5, FallingAnnihilationBomb.START_Y, center.getZ() + 0.5,
                    center.getY(), false, detKey);
            boolean bombAdded = level.addFreshEntity(bomb);
            if (!bombAdded) {
                throw new AssertionError("falling bomb entity was not added");
            }
            for (int i = 0; i < 150; i++) {
                bomb.tick();
            }
            passed = check(Math.abs(bomb.getY() - 300.0D) < 1e-6
                            && !bomb.isRemoved() && NukeTicketLedger.hasOwner(detKey),
                    passed, "falling bomb descends linearly to the midpoint while holding its ticket");

            int beforeFuseEnd = FallingAnnihilationBomb.FUSE_TICKS - 1;
            for (int i = 150; i < beforeFuseEnd; i++) {
                bomb.tick();
            }
            double expectedBeforeEnd = FallingAnnihilationBomb.START_Y
                    + (center.getY() - FallingAnnihilationBomb.START_Y)
                    * (beforeFuseEnd / (double) FallingAnnihilationBomb.FUSE_TICKS);
            passed = check(!bomb.isRemoved() && NukeTicketLedger.hasOwner(detKey)
                            && Math.abs(bomb.getY() - expectedBeforeEnd) < 1e-6,
                    passed, "falling bomb stays alive and on its descent path one tick before fuse end");

            bomb.tick();
            passed = check(bomb.isRemoved() && NukeTicketLedger.hasOwner(detKey)
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1,
                    passed, "bomb hands off to detonation at fuse end and keeps the ticket");
            bomb = null;

            NukeDetonationManager.onServerTick(new ServerTickEvent.Post(() -> true, server));
            passed = check(target.isDeadOrDying() || target.getHealth() <= 0.0F,
                    passed, "detonation discovers and kills the dummy living target");

            int finishTick = -1;
            for (int tick = 2; tick <= 420; tick++) {
                NukeDetonationManager.onServerTick(new ServerTickEvent.Post(() -> true, server));
                if (!NukeTicketLedger.hasOwner(detKey)) {
                    finishTick = tick;
                    break;
                }
            }
            passed = check(finishTick >= 200 && finishTick <= 210
                            && !NukeTicketLedger.hasOwner(detKey)
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0
                            && NukeTicketLedger.activeOwners() == baseOwners,
                    passed, "no-destroy detonation finishes after its discovery window and releases tickets");
            LOG.info("[bomb-probe] detonation finishTick={}", finishTick);

            boolean earlyMain = NukeTicketLedger.acquireMain(level, earlyKey, detChunk,
                    NukeConstants.CHUNK_TICKET_RADIUS);
            earlyBomb = new FallingAnnihilationBomb(ModEntities.ANNIHILATION_BOMB.get(), level,
                    center.getX() + 0.5, FallingAnnihilationBomb.START_Y, center.getZ() + 0.5,
                    center.getY(), false, earlyKey);
            boolean earlyAdded = level.addFreshEntity(earlyBomb);
            for (int i = 0; i < 10; i++) {
                earlyBomb.tick();
            }
            boolean aliveBeforeDiscard = !earlyBomb.isRemoved() && NukeTicketLedger.hasOwner(earlyKey);
            earlyBomb.discard();
            passed = check(earlyMain && earlyAdded && aliveBeforeDiscard && earlyBomb.isRemoved()
                            && !NukeTicketLedger.hasOwner(earlyKey)
                            && NukeTicketLedger.mainRefCount(detChunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0
                            && NukeTicketLedger.activeOwners() == baseOwners,
                    passed, "discarding a falling bomb before handoff releases its ticket");
            earlyBomb = null;
            LOG.info("[bomb-probe] bomb smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bomb-probe] bomb smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                for (int i = 0; i < 450 && NukeTicketLedger.hasOwner(detKey); i++) {
                    NukeDetonationManager.onServerTick(new ServerTickEvent.Post(() -> true, server));
                }
                if (bomb != null && !bomb.isRemoved()) {
                    bomb.discard();
                }
                if (earlyBomb != null && !earlyBomb.isRemoved()) {
                    earlyBomb.discard();
                }
                if (target != null && !target.isRemoved()) {
                    target.discard();
                }
                level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(8), entity -> true)
                        .forEach(ItemEntity::discard);
                NukeTicketLedger.releaseOwner(level, ownerA);
                NukeTicketLedger.releaseOwner(level, ownerB);
                NukeTicketLedger.releaseOwner(level, detKey);
                NukeTicketLedger.releaseOwner(level, earlyKey);
                if (target != null) {
                    forgetVictim(target.getUUID());
                }
                if (visibilityNudged) {
                    nudgeChunkVisibility(level, detChunk, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[bomb-probe] bomb smoke cleanup complete (activeOwners={})",
                        NukeTicketLedger.activeOwners());
            } catch (Throwable cleanupFailure) {
                LOG.error("[bomb-probe] bomb smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static void forgetVictim(UUID id) {
        try {
            java.lang.reflect.Field field = NukeDetonationManager.class.getDeclaredField("VICTIMS");
            field.setAccessible(true);
            if (field.get(null) instanceof java.util.Map<?, ?> victims) {
                victims.remove(id);
            }
        } catch (ReflectiveOperationException ignored) {
            // Dev-only hygiene: dangling entries expire on their own after the lock window.
        }
    }

    /** Test scaffolding for the headless server: see InterfaceRuntimeProbe's chunk visibility nudge. */
    @SuppressWarnings("unchecked")
    private static void nudgeChunkVisibility(ServerLevel level, ChunkPos pos, FullChunkStatus status) {
        try {
            java.lang.reflect.Field field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            PersistentEntitySectionManager<Entity> entityManager =
                    (PersistentEntitySectionManager<Entity>) field.get(level);
            entityManager.updateChunkStatus(pos, status);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot access ServerLevel.entityManager", failure);
        }
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bomb-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
