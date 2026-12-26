package com.superbia.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 雷电承载核心（{@code pride_copper_core}）。
 *
 * <p>蓄力 2 秒后：在玩家周围 <b>半径 8 格</b>内随机位置召唤闪电，
 * 并把当前维度切换为雷暴（无天气系统的维度只落雷、不改天气）。冷却 <b>300 秒</b>。</p>
 */
public class LightningCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 6000;
    private static final int STRIKE_RADIUS = 8;

    public LightningCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        var random = level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2.0;
        double dist = 1.0 + random.nextDouble() * (STRIKE_RADIUS - 1.0);
        int x = (int) Math.floor(player.getX() + Math.cos(angle) * dist);
        int z = (int) Math.floor(player.getZ() + Math.sin(angle) * dist);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        BlockPos pos = new BlockPos(x, y, z);

        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            level.addFreshEntity(bolt);
        }
        if (level.dimensionType().hasSkyLight()) {
            var weather = level.getWeatherData();
            weather.setClearWeatherTime(0);
            weather.setRainTime(6000);
            weather.setThunderTime(6000);
            weather.setRaining(true);
            weather.setThundering(true);
        }
    }
}
