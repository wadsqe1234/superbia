package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.item.SuperbiaBowItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 客户端：让**拉弓动作**跟随自动连射的节奏循环。
 *
 * <p>问题背景：服务端每 10 tick 发射一次并重新 {@code startUsingItem}，
 * 但客户端的 {@code useItemRemainingTicks} 是自己递减的，服务端重置不会同步过来 ——
 * 表现就是"一直保持满弦姿势、看不到重新拉弓"。</p>
 *
 * <p>这里在客户端同样做一次"满弦 → 释放 → 重新开始使用"，让
 * {@code pull} 谓词从 0 重新涨到 1，于是每发之间都能看到完整的拉弓上弦动作。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class BowClientCycle {
    private BowClientCycle() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.isUsingItem()) {
            return;
        }
        ItemStack using = player.getUseItem();
        if (!using.is(ModItems.SUPERBIA_BOW.get())) {
            return;
        }
        int used = using.getUseDuration(player) - player.getUseItemRemainingTicks();
        if (used < SuperbiaBowItem.FULL_DRAW_TICKS) {
            return;
        }
        InteractionHand hand = player.getUsedItemHand();
        player.releaseUsingItem();
        if (player.getItemInHand(hand).is(ModItems.SUPERBIA_BOW.get())) {
            player.startUsingItem(hand);
        }
    }
}
