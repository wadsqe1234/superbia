package com.superbia.bomb;

import com.superbia.tag.ModTags;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

/**
 * 按区块批量清除球形范围内的方块：在后台副本语义的 section 副本上修改调色板，
 * 主线程只交换变化的 section、修正高度图/光照并整块重发客户端。
 */
final class NukeChunkCarver {
    private NukeChunkCarver() {}

    /** 返回本区块实际清除的方块数量。必须在服务端主线程调用。 */
    static int clearChunk(ServerLevel level, LevelChunk chunk, double cx, double cy, double cz, double radius) {
        if (level.isDebug()) {
            return 0;
        }
        LevelChunkSection[] live = chunk.getSections();
        LevelChunkSection[] replacements = new LevelChunkSection[live.length];
        boolean[] changed = new boolean[live.length];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        double r2 = radius * radius;
        int removed = 0;

        for (int i = 0; i < live.length; i++) {
            LevelChunkSection section = live[i];
            if (section == null || section.hasOnlyAir()) {
                continue;
            }
            int sectionY = level.getSectionYFromSectionIndex(i);
            int baseY = sectionY << 4;
            if (baseY + 15 < cy - radius || baseY > cy + radius) {
                continue;
            }
            LevelChunkSection copy = null;
            for (int lx = 0; lx < 16; lx++) {
                double dx = minX + lx + 0.5D - cx;
                for (int lz = 0; lz < 16; lz++) {
                    double dz = minZ + lz + 0.5D - cz;
                    double horiz = dx * dx + dz * dz;
                    if (horiz > r2) {
                        continue;
                    }
                    double span = Math.sqrt(r2 - horiz);
                    int yLo = Math.max(baseY, (int) Math.ceil(cy - span - 0.5D));
                    int yHi = Math.min(baseY + 15, (int) Math.floor(cy + span - 0.5D));
                    for (int y = yLo; y <= yHi; y++) {
                        double dy = y + 0.5D - cy;
                        if (dx * dx + dy * dy + dz * dz > r2) {
                            continue;
                        }
                        int ly = y - baseY;
                        LevelChunkSection source = copy != null ? copy : section;
                        BlockState state = source.getBlockState(lx, ly, lz);
                        if (state.isAir()) {
                            continue;
                        }
                        // 水、岩浆、其它模组流体及含水方块全部保留。
                        if (!state.getFluidState().isEmpty()) {
                            continue;
                        }
                        pos.set(minX + lx, y, minZ + lz);
                        // 生存模式不可破坏（硬度 < 0）的方块保留。
                        if (state.getDestroySpeed(level, pos) < 0.0F) {
                            continue;
                        }
                        // Data-driven immunity tag: protected blocks survive the clearing pass untouched.
                        if (state.is(ModTags.ANNIHILATION_BOMB_IMMUNITY)) {
                            continue;
                        }
                        if (copy == null) {
                            copy = copySection(section);
                        }
                        copy.setBlockState(lx, ly, lz, Blocks.AIR.defaultBlockState(), false);
                        removed++;
                    }
                }
            }
            if (copy != null) {
                replacements[i] = copy;
                changed[i] = true;
            }
        }
        if (removed == 0) {
            return 0;
        }

        // 主线程一次性换入所有变化的 section。
        for (int i = 0; i < live.length; i++) {
            if (changed[i]) {
                live[i] = replacements[i];
            }
        }

        // 方块实体：对应位置已不再是同类方块实体则移除（无掉落）。
        for (BlockPos bePos : new ArrayList<>(chunk.getBlockEntities().keySet())) {
            var be = chunk.getBlockEntities().get(bePos);
            BlockState now = chunk.getBlockState(bePos);
            if (be != null && (!now.hasBlockEntity() || now.getBlock() != be.getBlockState().getBlock())) {
                chunk.removeBlockEntity(bePos);
            }
        }

        // 重算原版高度图与天空光源，再交给线程化光照引擎重新传播；最后整块重发。
        EnumSet<Heightmap.Types> heightTypes = EnumSet.noneOf(Heightmap.Types.class);
        for (Heightmap.Types type : Heightmap.Types.values()) {
            if (chunk.hasPrimedHeightmap(type)) {
                heightTypes.add(type);
            }
        }
        if (heightTypes.isEmpty()) {
            heightTypes = EnumSet.allOf(Heightmap.Types.class);
        }
        for (Heightmap.Types type : heightTypes) {
            Arrays.fill(chunk.getOrCreateHeightmapUnprimed(type).getRawData(), 0L);
        }
        Heightmap.primeHeightmaps(chunk, heightTypes);
        chunk.initializeLightSources();

        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        for (int i = 0; i < live.length; i++) {
            if (changed[i]) {
                light.updateSectionStatus(SectionPos.of(chunk.getPos(), level.getSectionYFromSectionIndex(i)),
                        live[i].hasOnlyAir());
            }
        }
        light.propagateLightSources(chunk.getPos());
        chunk.markUnsaved();

        List<ServerPlayer> players = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
        if (!players.isEmpty()) {
            ClientboundLevelChunkWithLightPacket packet =
                    new ClientboundLevelChunkWithLightPacket(chunk, light, null, null);
            for (ServerPlayer player : players) {
                player.connection.send(packet);
            }
            light.lightChunk(chunk, true).thenRun(() -> level.getServer().execute(() -> {
                List<ServerPlayer> watch = level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
                if (!watch.isEmpty()) {
                    ClientboundLightUpdatePacket lightPacket =
                            new ClientboundLightUpdatePacket(chunk.getPos(), light, null, null);
                    for (ServerPlayer player : watch) {
                        player.connection.send(lightPacket);
                    }
                }
            }));
        } else {
            light.lightChunk(chunk, true);
        }
        return removed;
    }

    /**
     * 通过序列化/反序列化复制 section 状态，得到 onResize 回调指向自身容器的独立副本。
     * 直接使用 {@code getStates().copy()} 会保留指向原容器的调色板回调，导致单值调色板
     * （bits=0）扩容时仍写入原存储并抛出 ZeroBitStorage 越界异常。
     */
    private static LevelChunkSection copySection(LevelChunkSection live) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(live.getStates().getSerializedSize()));
        try {
            live.getStates().write(buf);
            PalettedContainer<BlockState> states = new PalettedContainer<>(Blocks.AIR.defaultBlockState(),
                    Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY));
            states.read(buf);
            return new LevelChunkSection(states, live.getBiomes());
        } finally {
            buf.release();
        }
    }
}
