package com.superbia.event;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 虚空救援：记录并校验安全落点，找不到最后安全点时在附近或出生点搜索可站立位置。 */
final class VoidRescue {
    private VoidRescue() {}

    private static final Map<UUID, SafeSpot> LAST_SAFE = new ConcurrentHashMap<>();
    private static final double HALF_WIDTH = 0.3D;
    private static final double HEIGHT = 1.8D;

    /** 安全落脚点：维度 + 坐标。 */
    private record SafeSpot(ResourceKey<Level> dim, double x, double y, double z, float yaw, float pitch) {}

    /** 玩家站立且脚下有可站立方块时记录最后安全位置。 */
    static void recordIfSafe(Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        ServerLevel level = sp.level();
        double x = sp.getX();
        double y = sp.getY();
        double z = sp.getZ();
        if (!sp.onGround() || sp.isPassenger()
                || y <= level.getMinY() + 8
                || y >= level.getMaxY() - 8) {
            return;
        }
        if (isSafeStand(sp, level, x, y, z)) {
            LAST_SAFE.put(sp.getUUID(), new SafeSpot(level.dimension(), x, y, z, sp.getYRot(), sp.getXRot()));
        }
    }

    /** 把虚空中的玩家拉回可用落点；返回是否成功传送。 */
    static boolean rescue(Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }
        ServerLevel level = sp.level();
        SafeSpot last = LAST_SAFE.get(sp.getUUID());
        if (last != null && last.dim().equals(level.dimension())) {
            if (isSafeStand(sp, level, last.x(), last.y(), last.z())) {
                return teleport(sp, level, last, "\u00a7b已把你从虚空拉回最后的安全位置");
            }
            SafeSpot nearby = findSafeSpot(sp, level, last.x(), last.z(), 16);
            if (nearby != null) {
                return teleport(sp, level, nearby, "\u00a7b已把你从虚空拉回最后的安全位置");
            }
        }
        BlockPos spawn = level.getRespawnData().pos();
        SafeSpot atSpawn = findSafeSpot(sp, level, spawn.getX() + 0.5D, spawn.getZ() + 0.5D, 32);
        if (atSpawn != null) {
            return teleport(sp, level, atSpawn, "\u00a7b已把你从虚空拉回当前维度出生点");
        }
        ServerPlayer.RespawnConfig respawnConfig = sp.getRespawnConfig();
        if (respawnConfig != null) {
            BlockPos respawnPos = respawnConfig.respawnData().pos();
            ResourceKey<Level> respawnDim = respawnConfig.respawnData().dimension();
            ServerLevel respawnLevel = level.getServer().getLevel(respawnDim);
            if (respawnLevel != null) {
                SafeSpot atRespawn = findSafeSpot(sp, respawnLevel, respawnPos.getX() + 0.5D,
                        respawnPos.getZ() + 0.5D, 16);
                if (atRespawn != null) {
                    return teleport(sp, respawnLevel, atRespawn, "\u00a7b已把你从虚空拉回重生点");
                }
            }
        }
        MinecraftServer server = level.getServer();
        if (server != null) {
            ServerLevel overworld = server.overworld();
            BlockPos worldSpawn = overworld.getRespawnData().pos();
            SafeSpot atWorldSpawn = findSafeSpot(sp, overworld, worldSpawn.getX() + 0.5D,
                    worldSpawn.getZ() + 0.5D, 64);
            if (atWorldSpawn != null) {
                return teleport(sp, overworld, atWorldSpawn, "\u00a7b已把你从虚空拉回主世界出生点");
            }
        }
        return false;
    }

    private static boolean teleport(ServerPlayer sp, ServerLevel level, SafeSpot spot, String message) {
        sp.teleportTo(level, spot.x(), spot.y(), spot.z(), Set.of(), spot.yaw(), spot.pitch(), true);
        LAST_SAFE.put(sp.getUUID(), new SafeSpot(level.dimension(), spot.x(), spot.y(), spot.z(),
                spot.yaw(), spot.pitch()));
        sp.sendSystemMessage(Component.literal(message), true);
        return true;
    }

    /** 从 origin 向外逐圈搜索第一个可站立落点。 */
    private static SafeSpot findSafeSpot(ServerPlayer player, ServerLevel level, double originX, double originZ, int radius) {
        int cx = (int) Math.floor(originX);
        int cz = (int) Math.floor(originZ);
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int x = cx + dx;
                    int z = cz + dz;
                    if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                        continue;
                    }
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (top <= level.getMinY() || top >= level.getMaxY()) {
                        continue;
                    }
                    double fx = x + 0.5D;
                    double fz = z + 0.5D;
                    double fy = top;
                    if (isSafeStand(player, level, fx, fy, fz)) {
                        return new SafeSpot(level.dimension(), fx, fy, fz, player.getYRot(), player.getXRot());
                    }
                }
            }
        }
        return null;
    }

    /** 脚下有碰撞支撑、身体空间无碰撞且不在流体中的位置视为可站立。 */
    private static boolean isSafeStand(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        if (y <= level.getMinY() || y >= level.getMaxY()) {
            return false;
        }
        BlockPos supportPos = BlockPos.containing(x, y - 0.02D, z);
        if (!level.isInWorldBounds(supportPos) || !level.hasChunkAt(supportPos)) {
            return false;
        }
        BlockState support = level.getBlockState(supportPos);
        if (support.isAir() || !support.getFluidState().isEmpty()) {
            return false;
        }
        VoxelShape shape = support.getCollisionShape(level, supportPos);
        if (shape.isEmpty()) {
            return false;
        }
        BlockPos feetPos = BlockPos.containing(x, y + 0.01D, z);
        BlockPos headPos = BlockPos.containing(x, y + 1.0D, z);
        if (!level.getFluidState(feetPos).isEmpty() || !level.getFluidState(headPos).isEmpty()) {
            return false;
        }
        AABB box = new AABB(x - HALF_WIDTH, y, z - HALF_WIDTH,
                x + HALF_WIDTH, y + HEIGHT, z + HALF_WIDTH);
        return level.noCollision(player, box);
    }
}
