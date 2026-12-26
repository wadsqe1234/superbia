package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;

/**
 * 远古记忆核心：蓄满 2 秒后必定获得一个岩浆桶，另有 50% 概率多获一个下界合金碎片。
 *
 * <p>它原本是多方块结构的催化剂，该职能取消后改为可主动使用；
 * 与其它核心共用基类的蓄力规则（含 30 秒虚弱 I 的代价）。</p>
 */
public final class MemoryCoreItem extends ChargeCoreItem {
    public MemoryCoreItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return 120 * 20;   // 120 秒：产出岩浆桶，冷却给足
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.LAVA_BUCKET));
        if (level.getRandom().nextFloat() < 0.5F) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Items.NETHERITE_SCRAP));
        }
    }
}
