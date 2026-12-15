package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.combat.RawState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 防缴械（**Mixin 版**）：槽位写入被 {@code MixinInventorySetItem} 拒绝，这里只负责"掉落物不出生"。
 *
 * <h2>两层分工</h2>
 * <ol>
 *   <li><b>{@code MixinInventorySetItem}</b>：受保护物品所在槽位**不允许被写成空** →
 *       强制缴械执行 `setInventorySlotContents(i, EMPTY)` 时物品**从未离开背包**；</li>
 *   <li><b>本类</b>：缴械方通常先 `entityDropItem(stack)` 再清槽，所以那个掉落物实体必须**不让它进入世界**，
 *       否则玩家身上和地上各一份（复制）。</li>
 * </ol>
 *
 * <h2>为什么比旧版简单</h2>
 * 旧版要靠"拦掉落 → 下一 tick 检查身上有没有 → 没有就回填"，因为槽位确实被清了。
 * 现在槽位不会被清，所以：
 * <ul>
 *   <li>删掉了 `PENDING` 回填队列；</li>
 *   <li>删掉了 `ServerTickEvent` 的回填逻辑；</li>
 *   <li>删掉了"护甲槽/背包放回"的定位代码。</li>
 * </ul>
 *
 * <h2>主动丢弃仍然放行</h2>
 * `Player#drop` 走的是 `Inventory#removeItem`（直接操作内部列表），**不经过 `setItem`**，
 * 所以在 mixin 那层天然放行；掉落物实体则在 {@link ItemTossEvent} 里登记后放行。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class AntiDisarm {
    private AntiDisarm() {}

    /** 玩家主动丢弃的实体（按身份登记，只在本次生成时放行一次）。 */
    private static final Set<ItemEntity> PLAYER_TOSSED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /** 拦截半径（格，配置项，默认 6.0）。 */
    private static double range() {
        return com.superbia.SuperbiaConfig.antiDisarmRange();
    }

    /** 是否属于我们受保护的装备：剑、四件工具、弓、四件套。 */
    public static boolean isProtectedItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item == ModItems.SUPERBIA_SWORD.get()
                || item == ModItems.SUPERBIA_PICKAXE.get()
                || item == ModItems.SUPERBIA_AXE.get()
                || item == ModItems.SUPERBIA_SHOVEL.get()
                || item == ModItems.SUPERBIA_HOE.get()
                || item == ModItems.SUPERBIA_BOW.get()
                || item == ModItems.SUPERBIA_HELMET.get()
                || item == ModItems.SUPERBIA_CHESTPLATE.get()
                || item == ModItems.SUPERBIA_LEGGINGS.get()
                || item == ModItems.SUPERBIA_BOOTS.get();
    }

    private static boolean isArmor(Item item) {
        return item == ModItems.SUPERBIA_HELMET.get()
                || item == ModItems.SUPERBIA_CHESTPLATE.get()
                || item == ModItems.SUPERBIA_LEGGINGS.get()
                || item == ModItems.SUPERBIA_BOOTS.get();
    }

    /**
     * 保护口径（**保护物品，不保护人**）：
     * <ul>
     *   <li>剑：玩家身上任意槽位有它即保护；</li>
     *   <li>盔甲件：需要玩家穿齐四件。</li>
     * </ul>
     */
    public static boolean protects(Player player, Item item) {
        if (player == null) {
            return false;
        }
        if (isArmor(item)) {
            return SuperbiaSetGuard.isFullSet(player);
        }
        // 剑 / 镐 / 斧 / 铲 / 锄 / 弓：只要这个物品此刻还在玩家身上（任意槽位）就保护。
        // 说明：缴械方的典型顺序是"先丢出实体、再清空槽位"，物品进世界时仍在身上 → 能被拦下；
        // 而旧版额外加的"穿齐四件也算"会让**附近任意属于我们的掉落物**都被取消，
        // 连别人的掉落物也会被吞，属于过度保护，这里去掉。
        return hasItem(player, item);
    }

    private static boolean hasItem(Player player, Item item) {
        if (player.getMainHandItem().is(item) || player.getOffhandItem().is(item)) {
            return true;
        }
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) {
                return true;
            }
        }
        for (ItemStack s : player.getInventory().armor) {
            if (s.is(item)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 登记**玩家主动丢弃**：只观察、绝不取消
     * （1.12.2 的教训：取消 ItemTossEvent 会让 `player.dropItem(...)` 返回 null，
     * 旧版 boss 的 `item.setPickupDelay(90)` 直接 NPE 崩服）。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onToss(ItemTossEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (!isProtectedItem(event.getEntity().getItem())) {
            return;
        }
        PLAYER_TOSSED.add(event.getEntity());
    }

    /** 强制缴械产生的掉落物：不让它进入世界（槽位里的那份还在，进来就是复制）。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof ItemEntity itemEntity)) {
            return;
        }
        ItemStack stack = itemEntity.getItem();
        if (!isProtectedItem(stack)) {
            return;
        }
        if (PLAYER_TOSSED.remove(itemEntity)) {
            return;                         // 玩家自己丢的，放行
        }
        if (findOwnerNear(itemEntity, stack.getItem()) == null) {
            return;                         // 附近没有受保护的玩家 → 与防缴械无关
        }
        event.setCanceled(true);
    }

    private static Player findOwnerNear(ItemEntity itemEntity, Item item) {
        Player best = null;
        double bestDist = range() * range();
        for (Player player : itemEntity.level().players()) {
            if (!(player instanceof ServerPlayer) || RawState.deadOrDying(player)) {
                continue;
            }
            if (!protects(player, item)) {
                continue;
            }
            double d = player.distanceToSqr(itemEntity);
            if (d < bestDist) {
                bestDist = d;
                best = player;
            }
        }
        return best;
    }
}
