package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 永恒燃烧核心（{@code pride_coal_core}）。
 *
 * <p>蓄力 2 秒后随机获得：熔炉 **50%** / 烟熏炉 **25%** / 高炉 **25%**，
 * 外加 **64 个木炭**。冷却 <b>120 秒</b>。</p>
 */
public class SmeltingCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 2400;

    public SmeltingCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        int roll = level.getRandom().nextInt(100);
        ItemStack appliance;
        if (roll < 50) {
            appliance = new ItemStack(Items.FURNACE);
        } else if (roll < 75) {
            appliance = new ItemStack(Items.SMOKER);
        } else {
            appliance = new ItemStack(Items.BLAST_FURNACE);
        }

        drop(level, player, appliance);
        drop(level, player, new ItemStack(Items.CHARCOAL, 64));
    }

    private static void drop(ServerLevel level, Player player, ItemStack stack) {
        ItemEntity entity = new ItemEntity(level,
                player.getX() + (level.getRandom().nextDouble() - 0.5) * 1.2,
                player.getY() + 0.4,
                player.getZ() + (level.getRandom().nextDouble() - 0.5) * 1.2,
                stack);
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }
}
