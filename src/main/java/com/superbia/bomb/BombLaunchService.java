package com.superbia.bomb;

import com.superbia.ModEntities;
import com.superbia.ModItems;
import com.superbia.SuperbiaConfig;
import com.superbia.entity.FallingAnnihilationBomb;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** 湮灭弹发射：服务端校验、冷却、发射距离限制与目标区域区块票据。 */
public final class BombLaunchService {
    private BombLaunchService() {}

    /** 发射后的物品冷却：300 秒。 */
    public static final int COOLDOWN_TICKS = 6000;

    /** 处理客户端发射请求；仅服务端主线程调用。 */
    public static boolean launch(ServerPlayer player, int x, int z, boolean requestedDestroy) {
        if (player == null || player.isRemoved()) {
            return false;
        }
        Item bomb = ModItems.UNSTABLE_SUPERBIA_BOMB.get();
        if (!holdsBomb(player, bomb) || player.getCooldowns().isOnCooldown(bomb)) {
            return false;
        }
        if (x < -BombLaunchPayload.MAX_COORD || x > BombLaunchPayload.MAX_COORD
                || z < -BombLaunchPayload.MAX_COORD || z > BombLaunchPayload.MAX_COORD) {
            player.displayClientMessage(Component.translatable("gui.superbia.bomb.out_of_range"), true);
            return false;
        }
        double dx = x + 0.5D - player.getX();
        double dz = z + 0.5D - player.getZ();
        double range = NukeConstants.LAUNCH_RANGE;
        if (dx * dx + dz * dz > range * range) {
            player.displayClientMessage(Component.translatable("gui.superbia.bomb.too_far"), true);
            return false;
        }
        // 配置关闭时，无论客户端选择什么，都强制不破坏方块；其它效果照常。
        boolean destroyBlocks = requestedDestroy && SuperbiaConfig.bombBlockDestructionAllowed();

        ServerLevel level = player.serverLevel();
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
        long ticketKey = NukeConstants.nextTicketKey();
        // 发射时只对爆心附近小范围（半径 2 区块）保持加载并允许实体 tick；其余受影响区块由
        // NukeDetonationManager 以单区块票据窗口流式加载，处理完即释放。
        level.getChunkSource().addRegionTicket(NukeConstants.TICKET, chunkPos,
                NukeConstants.CHUNK_TICKET_RADIUS, ticketKey, true);
        level.getChunk(chunkX, chunkZ);
        int targetY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        FallingAnnihilationBomb entity = new FallingAnnihilationBomb(ModEntities.ANNIHILATION_BOMB.get(), level,
                x + 0.5D, FallingAnnihilationBomb.START_Y, z + 0.5D, targetY, destroyBlocks, ticketKey);
        if (!level.addFreshEntity(entity)) {
            level.getChunkSource().removeRegionTicket(NukeConstants.TICKET, chunkPos,
                    NukeConstants.CHUNK_TICKET_RADIUS, ticketKey, true);
            return false;
        }
        player.getCooldowns().addCooldown(bomb, COOLDOWN_TICKS);
        NukeStrikePayload.sendToLevel(level, x + 0.5D, targetY, z + 0.5D, FallingAnnihilationBomb.FUSE_TICKS);
        player.displayClientMessage(Component.translatable("message.superbia.bomb.launched", x, z), true);
        return true;
    }

    private static boolean holdsBomb(ServerPlayer player, Item bomb) {
        return player.getMainHandItem().is(bomb) || player.getOffhandItem().is(bomb);
    }
}
