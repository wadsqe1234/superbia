package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.combat.RawState;
import com.superbia.tag.ModTags;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 防缴械：受保护物品（物品标签 {@code superbia:anti_disarm}）的保护逻辑。
 *
 * <ul>
 *   <li>掉落物层：强制缴械产生的新掉落物若落在带着该物品的玩家附近，则取消其进入世界；
 *       玩家主动丢弃的掉落物经 {@link ItemTossEvent} 登记后放行。</li>
 *   <li>槽位层：刚被拦截的强制缴械掉落物之后，同一玩家在短时间内对同一物品的清槽写入
 *       （{@code Inventory#setItem}）会被拒绝，防止“丢出物被拦、槽位却仍被清空”。
 *       只在这段短窗口内生效；玩家界面内的正常操作（经由 {@code Slot} 写入）与期间发生的
 *       其他转移（背包内该物品总数变化）一律放行，避免阻挡正常搬运造成复制。</li>
 * </ul>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class AntiDisarm {
    private AntiDisarm() {}

    /** 玩家主动丢弃的实体（按身份登记，只在本次生成时放行一次）。 */
    private static final Set<ItemEntity> PLAYER_TOSSED =
            Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * 被拦截的强制缴械掉落物对应的清槽窗口（tick）：窗口内仅对与掉落物相同的物品、
     * 且玩家背包中该物品总数未发生变化的写入生效。
     */
    private static final long PENDING_TICKS = 2L;
    private static final Map<UUID, List<PendingClear>> PENDING = new HashMap<>();

    /** 玩家界面槽位操作标记深度（{@code Slot#set} 期间允许清槽，避免热键交换等正常搬运被挡）。 */
    private static final ThreadLocal<Integer> SLOT_SET_DEPTH = ThreadLocal.withInitial(() -> 0);

    private record PendingClear(ItemStack stack, int totalCount, long tick) {}

    /** 拦截半径（格，配置项，默认 6.0）。 */
    private static double range() {
        return com.superbia.SuperbiaConfig.antiDisarmRange();
    }

    /** 是否属于受保护物品（标签 {@code superbia:anti_disarm}）。 */
    public static boolean isProtectedItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.is(ModTags.ANTI_DISARM);
    }

    /**
     * 保护口径（保护物品，不保护人）：受保护物品只要此刻还在玩家身上（穿在身上或放在
     * 主手/副手/背包/盔甲槽任一位置）就保护。
     */
    public static boolean protects(Player player, Item item) {
        return player != null && hasItem(player, item);
    }

    private static boolean hasItem(Player player, Item item) {
        return countItem(player, item) > 0;
    }

    private static int countItem(Player player, Item item) {
        int total = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) total += s.getCount();
        }
        for (ItemStack s : player.getInventory().armor) {
            if (s.is(item)) total += s.getCount();
        }
        for (ItemStack s : player.getInventory().offhand) {
            if (s.is(item)) total += s.getCount();
        }
        return total;
    }

    /** 玩家界面内的正常槽位操作：由 {@code MixinSlotActionGuard} 在 {@code Slot#set} 前后标记。 */
    public static void pushSlotAction() {
        SLOT_SET_DEPTH.set(SLOT_SET_DEPTH.get() + 1);
    }

    public static void popSlotAction() {
        int depth = SLOT_SET_DEPTH.get() - 1;
        SLOT_SET_DEPTH.set(Math.max(0, depth));
    }

    private static boolean inSlotAction() {
        return SLOT_SET_DEPTH.get() > 0;
    }

    /**
     * 供 {@code MixinInventorySetItem} 调用：返回 true 时拒绝这次槽位写入。
     * 仅当存在刚被拦截的强制缴械掉落物记录、写入会取走同一物品、且背包内该物品总数与
     * 拦截时一致（说明期间没有发生合法转移）时才算强制清槽；玩家界面操作直接放行。
     */
    public static boolean shouldBlockClear(ServerPlayer player, ItemStack oldStack, ItemStack newStack) {
        if (!isProtectedItem(oldStack)) {
            return false;
        }
        if (!newStack.isEmpty()
                && ItemStack.isSameItemSameComponents(oldStack, newStack)
                && newStack.getCount() >= oldStack.getCount()) {
            return false;   // 同物品堆叠/数量未减少，不涉及取走
        }
        long now = player.level().getGameTime();
        synchronized (PENDING) {
            List<PendingClear> list = PENDING.get(player.getUUID());
            if (list == null) {
                return false;
            }
            list.removeIf(p -> now - p.tick() > PENDING_TICKS);
            if (list.isEmpty()) {
                PENDING.remove(player.getUUID());
                return false;
            }
            int total = countItem(player, oldStack.getItem());
            int found = -1;
            for (int i = 0; i < list.size(); i++) {
                PendingClear p = list.get(i);
                if (p.totalCount() == total && ItemStack.isSameItemSameComponents(p.stack(), oldStack)) {
                    found = i;
                    break;
                }
            }
            if (found < 0) {
                return false;
            }
            // 一条记录对应一次被拦截的强制缴械尝试；无论结果如何都消费掉，避免影响后续写入。
            list.remove(found);
            if (list.isEmpty()) {
                PENDING.remove(player.getUUID());
            }
            return !inSlotAction();
        }
    }

    private static void rememberCancelledDrop(ServerPlayer owner, ItemStack droppedStack) {
        long now = owner.level().getGameTime();
        PendingClear pending = new PendingClear(
                droppedStack.copy(), countItem(owner, droppedStack.getItem()), now);
        synchronized (PENDING) {
            PENDING.values().removeIf(list -> {
                list.removeIf(p -> now - p.tick() > PENDING_TICKS);
                return list.isEmpty();
            });
            PENDING.computeIfAbsent(owner.getUUID(), id -> new ArrayList<>()).add(pending);
        }
    }

    /**
     * 登记玩家主动丢弃：只观察、绝不取消
     * （取消 ItemTossEvent 会让调用方拿到 null 掉落物实体，可能直接 NPE）。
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

    /** 强制缴械产生的掉落物：不让它进入世界；同时登记一条短时的清槽拦截记录。 */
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
        ServerPlayer owner = findOwnerNear(itemEntity, stack.getItem());
        if (owner == null) {
            return;                         // 附近没有携带该物品的玩家 → 与防缴械无关
        }
        event.setCanceled(true);
        rememberCancelledDrop(owner, stack);
    }

    private static ServerPlayer findOwnerNear(ItemEntity itemEntity, Item item) {
        ServerPlayer best = null;
        double bestDist = range() * range();
        for (Player player : itemEntity.level().players()) {
            if (!(player instanceof ServerPlayer serverPlayer) || RawState.deadOrDying(player)) {
                continue;
            }
            if (!protects(player, item)) {
                continue;
            }
            double d = player.distanceToSqr(itemEntity);
            if (d < bestDist) {
                bestDist = d;
                best = serverPlayer;
            }
        }
        return best;
    }
}
