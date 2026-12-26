package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.item.SuperbiaBowItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 傲慢之弓的**按住连射**：满弦即发射，并立刻重新开始蓄力。
 *
 * <p>实现要点：</p>
 * <ol>
 *   <li>只处理"正在使用、且用的就是我们弓"的玩家；</li>
 *   <li>已蓄力 ≥ {@link SuperbiaBowItem#FULL_DRAW_TICKS} 时调用 {@code releaseUsingItem()}
 *       —— 这会走我们重写过的 {@code releaseUsing}，生成箭矢；</li>
 *   <li>紧接着在同一 tick 里 {@code startUsingItem()} 重新开始蓄力，
 *       客户端仍处于"按住右键"状态，视觉上就是持续拉弓 + 连发。</li>
 * </ol>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BowAutoFire {
    private BowAutoFire() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.isUsingItem()) {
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
        // 重新开始蓄力：客户端仍按住右键时，看起来就是连续拉弓
        if (player.getItemInHand(hand).is(ModItems.SUPERBIA_BOW.get())) {
            player.startUsingItem(hand);
        }
    }
}
