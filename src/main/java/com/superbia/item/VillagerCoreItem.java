package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 村民倾倒核心（{@code pride_emerald_core}）。
 *
 * <p>蓄力 2 秒后：75% 在玩家周围半径 2 格内生成村民，25% 生成掠夺者。
 * 冷却 <b>300 秒</b>。手持时附近的村民会被吸引跟随（见 {@code event/VillagerLure}）。</p>
 */
public class VillagerCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 6000;
    private static final double SPAWN_RADIUS = 2.0;

    public VillagerCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        var random = level.getRandom();
        Entity spawned = random.nextInt(100) < 75
                ? EntityType.VILLAGER.create(level, EntitySpawnReason.MOB_SUMMONED)
                : EntityType.PILLAGER.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (spawned == null) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2.0;
        double dist = random.nextDouble() * SPAWN_RADIUS;
        spawned.snapTo(player.getX() + Math.cos(angle) * dist,
                player.getY(),
                player.getZ() + Math.sin(angle) * dist,
                random.nextFloat() * 360.0F, 0.0F);
        level.addFreshEntity(spawned);
    }
}
