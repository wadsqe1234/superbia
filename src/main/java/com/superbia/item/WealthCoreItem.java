package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 财富象征核心（{@code pride_gold_core}）。
 *
 * <p>蓄力 2 秒后随机获得：金胡萝卜 90% / 金苹果 9% / 附魔金苹果 1%。冷却 <b>60 秒</b>。</p>
 */
public class WealthCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 1200;

    public WealthCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        ItemStack prize;
        int roll = level.getRandom().nextInt(100);
        if (roll < 90) {
            prize = new ItemStack(Items.GOLDEN_CARROT);
        } else if (roll < 99) {
            prize = new ItemStack(Items.GOLDEN_APPLE);
        } else {
            prize = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
        }
        ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.4, player.getZ(), prize);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6F, 1.4F);
    }
}
