package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.tag.ModTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * 让物品标签 {@code superbia:immortal} 内的物品，其掉落物形态**不可摧毁、也不会消失**。
 *
 * <p>处理两种情况：新生成的 {@link ItemEntity}（丢弃 / 死亡掉落 / 容器被破坏），
 * 以及存档加载时已经在世界里的掉落物。</p>
 *
 * <p>手段：</p>
 * <ul>
 *   <li>{@code setUnlimitedLifetime()}：取消 5 分钟自动消失；</li>
 *   <li>{@code setInvulnerable(true)}：免疫岩浆、火焰、仙人掌、爆炸。</li>
 * </ul>
 *
 * <p>仍然会消失的情况：掉进虚空、被 {@code /kill} 等指令清除。</p>
 *
 * <p>注意：爆炸的豁免由 {@code Superbia} 里的 {@code ExplosionEvent.Detonate} 监听实现
 * （爆炸会把实体从受影响列表带走，{@code invulnerable} 本身挡不住），两者都以
 * {@code isInvulnerable()} 为准。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ImmortalItems {
    private ImmortalItems() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        ItemStack stack = item.getItem();
        if (stack.is(ModTags.IMMORTAL)) {
            // 不朽：不消失 + 不可摧毁
            item.setUnlimitedLifetime();
            item.setInvulnerable(true);
        } else if (stack.is(ModTags.HARDEN)) {
            // 坚固：不可摧毁，但仍会按原版时间消失
            item.setInvulnerable(true);
        }
    }

}
