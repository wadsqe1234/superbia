package com.superbia.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 电路创意核心（{@code pride_redstone_core}）。
 *
 * <p>蓄力 2 秒后只在聊天框提示"你感觉自己获得了一些新的灵感。"，无实际作用。
 * 冷却 <b>60 秒</b>。</p>
 */
public class InspirationCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 1200;

    public InspirationCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        player.sendSystemMessage(Component.translatable("item.superbia.pride_redstone_core.inspiration"));
    }
}
