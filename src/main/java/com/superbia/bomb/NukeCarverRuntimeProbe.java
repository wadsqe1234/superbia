package com.superbia.bomb;

import com.superbia.DevFlags;
import com.superbia.ModBlocks;
import com.superbia.Superbia;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Development-only integration-server smoke probe for the annihilation-bomb block carver
 * ({@link NukeChunkCarver#clearChunk}): spherical removal, air/fluid/bedrock/immunity protection,
 * block-entity removal, section-boundary handling and untouched blocks outside the sphere.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class NukeCarverRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/nuke-carver-probe");
    private NukeCarverRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        ServerLevel level = event.getServer().overworld();
        BlockPos center = new BlockPos(392, 250, 392);
        ChunkPosRef chunkPos = new ChunkPosRef(center.getX() >> 4, center.getZ() >> 4);
        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        int passed = 0;
        try {
            LOG.info("[carver-probe] carver smoke begin at {} chunk=({},{})",
                    center, chunkPos.x, chunkPos.z);
            LevelChunk chunk = level.getChunk(chunkPos.x, chunkPos.z);
            List<BlockPos> removedPositions = new ArrayList<>();

            BlockPos pCenter = center;
            BlockPos pDirt = new BlockPos(394, 250, 392);
            BlockPos pGlass = new BlockPos(392, 250, 395);
            BlockPos pLog = new BlockPos(392, 251, 392);
            BlockPos pUpper = new BlockPos(392, 256, 392);
            BlockPos pDiag = new BlockPos(396, 254, 393);
            BlockPos pChest = new BlockPos(392, 250, 394);
            BlockPos pWater = new BlockPos(393, 249, 393);
            BlockPos pWaterlogged = new BlockPos(390, 250, 394);
            BlockPos pBedrock = new BlockPos(393, 251, 393);
            BlockPos pImmune = new BlockPos(389, 250, 392);
            BlockPos pOutside = new BlockPos(399, 250, 392);
            BlockPos pOutside2 = new BlockPos(387, 250, 397);

            place(level, originals, pCenter, Blocks.STONE.defaultBlockState());
            place(level, originals, pDirt, Blocks.DIRT.defaultBlockState());
            place(level, originals, pGlass, Blocks.GLASS.defaultBlockState());
            place(level, originals, pLog, Blocks.OAK_LOG.defaultBlockState());
            place(level, originals, pUpper, Blocks.STONE.defaultBlockState());
            place(level, originals, pDiag, Blocks.STONE.defaultBlockState());
            place(level, originals, pChest, Blocks.CHEST.defaultBlockState());
            place(level, originals, pWater, Blocks.WATER.defaultBlockState());
            place(level, originals, pWaterlogged,
                    Blocks.OAK_STAIRS.defaultBlockState()
                            .setValue(BlockStateProperties.WATERLOGGED, true));
            place(level, originals, pBedrock, Blocks.BEDROCK.defaultBlockState());
            place(level, originals, pImmune, ModBlocks.SUPERBIA_BLOCK.get().defaultBlockState());
            place(level, originals, pOutside, Blocks.STONE.defaultBlockState());
            place(level, originals, pOutside2, Blocks.STONE.defaultBlockState());
            removedPositions.add(pCenter);
            removedPositions.add(pDirt);
            removedPositions.add(pGlass);
            removedPositions.add(pLog);
            removedPositions.add(pUpper);
            removedPositions.add(pDiag);
            removedPositions.add(pChest);

            boolean setupOk = level.getBlockState(pCenter).is(Blocks.STONE)
                    && level.getBlockState(pWater).is(Blocks.WATER)
                    && level.getBlockState(pWaterlogged).is(Blocks.OAK_STAIRS)
                    && level.getBlockState(pWaterlogged).getValue(BlockStateProperties.WATERLOGGED)
                    && level.getBlockState(pBedrock).is(Blocks.BEDROCK)
                    && level.getBlockState(pImmune).is(ModBlocks.SUPERBIA_BLOCK.get())
                    && level.getBlockEntity(pChest) != null;
            passed = check(setupOk, passed,
                    "carver test blocks, water, waterlogged stairs, bedrock, immune block and chest BE are placed");

            int removed = NukeChunkCarver.clearChunk(level, chunk, center.getX() + 0.5D,
                    center.getY() + 0.5D, center.getZ() + 0.5D, 6.0D);
            passed = check(removed == removedPositions.size() && removed == 7, passed,
                    "clearChunk removes exactly the seven clearable blocks inside the sphere");

            boolean allRemoved = true;
            for (BlockPos pos : removedPositions) {
                if (!level.getBlockState(pos).isAir()) {
                    allRemoved = false;
                    LOG.warn("[carver-probe] position still not air after clear: {} -> {}",
                            pos, level.getBlockState(pos));
                }
            }
            passed = check(allRemoved, passed,
                    "stone, dirt, glass, log and chest blocks inside the sphere are cleared to air");

            passed = check(level.getBlockState(pWater).is(Blocks.WATER), passed,
                    "water source inside the sphere is preserved");

            passed = check(level.getBlockState(pWaterlogged).is(Blocks.OAK_STAIRS)
                            && level.getBlockState(pWaterlogged).getValue(BlockStateProperties.WATERLOGGED),
                    passed, "waterlogged stairs inside the sphere keep both block state and waterlogged flag");

            passed = check(level.getBlockState(pBedrock).is(Blocks.BEDROCK), passed,
                    "bedrock with negative destroy speed is preserved");

            passed = check(level.getBlockState(pImmune).is(ModBlocks.SUPERBIA_BLOCK.get()), passed,
                    "block in the annihilation bomb immunity tag is preserved");

            passed = check(level.getBlockState(pChest).isAir() && level.getBlockEntity(pChest) == null, passed,
                    "cleared chest loses its block entity without leaving a stale block entity");

            passed = check(level.getBlockState(pOutside).is(Blocks.STONE)
                            && level.getBlockState(pOutside2).is(Blocks.STONE),
                    passed, "stone blocks outside the sphere radius remain untouched");

            passed = check(level.getChunk(chunkPos.x, chunkPos.z) == chunk
                            && level.getBlockState(new BlockPos(388, 244, 397)).isAir(),
                    passed, "chunk stays loaded and untouched air positions stay air after heightmap/light refresh");

            LOG.info("[carver-probe] carver smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[carver-probe] carver smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                for (Map.Entry<BlockPos, BlockState> entry : originals.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), 3);
                }
                LOG.info("[carver-probe] carver smoke cleanup complete (restored={})", originals.size());
            } catch (Throwable cleanupFailure) {
                LOG.error("[carver-probe] carver smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static void place(ServerLevel level, Map<BlockPos, BlockState> originals,
                              BlockPos pos, BlockState state) {
        originals.putIfAbsent(pos, level.getBlockState(pos));
        level.setBlock(pos, state, 3);
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[carver-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }

    private record ChunkPosRef(int x, int z) {}
}
