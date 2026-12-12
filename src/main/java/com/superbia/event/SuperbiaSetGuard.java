package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 傲慢盔甲「第一组」全套守护：**免伤 + 死亡拦截 + 回血修复 + 缺口台账 + 卸甲宽限**。
 *
 * <h2>四层结构（沿用本模组 1.12.2 版本的守护设计）</h2>
 * <ol>
 *   <li><b>伤害全免</b>：{@link LivingIncomingDamageEvent}（HIGHEST + receiveCanceled）取消受保护玩家的一切受伤；</li>
 *   <li><b>死亡拦截</b>：{@link LivingDeathEvent}（HIGHEST + receiveCanceled）取消死亡并回血；</li>
 *   <li><b>每 tick 修复</b>：{@link PlayerTickEvent.Post} 把「直改血」类攻击造成的掉血补回去；</li>
 *   <li><b>缺口台账</b>：傲慢之剑砍全套玩家时记一笔固定伤害，修复目标是 {@code 最大生命 - 缺口}，
 *       所以剑的伤害不会被下一 tick 填平，可以累积致死（对齐 1.12.2 的 {@code swordPierceArmorDamage}）。</li>
 * </ol>
 *
 * <h2>卸甲宽限</h2>
 * 四件齐全时把倒计时刷到 {@link #GRACE_TICKS}，掉落一件后逐 tick 递减，期间仍然完全受保护；
 * 只对「曾经穿齐过」的玩家生效。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SuperbiaSetGuard {
    private SuperbiaSetGuard() {}

    /** 卸甲宽限（tick）：掉一件后仍保护 1 秒。 */
    public static final int GRACE_TICKS = 20;

    /** 傲慢之剑砍在穿齐四件套玩家身上的单次固定伤害（配置项，默认 10）。 */
    private static float swordVsArmorDamage() {
        return com.superbia.SuperbiaConfig.swordVsArmorDamage();
    }

    private static final Map<UUID, Integer> GRACE = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> DEFICIT = new ConcurrentHashMap<>();
    /** 破甲窗口：剑把血量压到 0 后放开死亡流程的 tick 数。 */
    private static final Map<UUID, Integer> BREACH = new ConcurrentHashMap<>();
    /** 连续处于虚空的 tick 数（用于救援，避免「免疫虚空 -> 永远坠落」）。 */
    private static final Map<UUID, Integer> VOID_TICKS = new ConcurrentHashMap<>();

    /**
     * 死亡**已经提交**的玩家：从这里开始守护层必须完全放手
     * （不补血、不刷宽限、也不拦实体移除）。
     *
     * <p>为什么必须记这个：原版重生的前置条件是血量 ≤ 0
     * （{@code ServerGamePacketListenerImpl} 里血量 > 0 时直接把重生请求丢弃）。
     * 只要在玩家死亡后还按「修复目标」回血，客户端点重生就会被服务端静默忽略，
     * 表现就是停在死亡界面且点不动。死亡一旦提交，残留的账本还必须清空，
     * 否则下一 tick 又会把死人补活。</p>
     */
    private static final java.util.Set<UUID> DEATH_COMMITTED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 同一 tick 内同一攻击者对本模组剑的目标只结算一次的记账键。 */
    private static final Map<String, Long> LAST_SWORD_HIT = new ConcurrentHashMap<>();
    /** 虚空里待这么久就触发救援（配置项）。 */
    private static int voidRescueTicks() {
        return com.superbia.SuperbiaConfig.voidRescueTicks();
    }

    /** 最后的安全落脚点（UUID -> 位置），用于虚空救援就地拉回，而不是送回出生点。 */
    private static final Map<UUID, SafeSpot> LAST_SAFE = new ConcurrentHashMap<>();

    /** 安全落脚点：维度 + 坐标。 */
    private record SafeSpot(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
                            double x, double y, double z, float yaw, float pitch) {}

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    /** 玩家此刻是否真的持有傲慢之剑（主手或副手）。 */
    private static boolean holdsSword(Player player) {
        return player.getMainHandItem().is(ModItems.SUPERBIA_SWORD.get())
                || player.getOffhandItem().is(ModItems.SUPERBIA_SWORD.get());
    }

    private static boolean has(Player player, EquipmentSlot slot, Item item) {
        return player.getItemBySlot(slot).is(item);
    }

    /** 严格判定：四个护甲槽此刻全是傲慢盔甲。 */
    public static boolean isFullSet(Player player) {
        if (player == null) {
            return false;
        }
        return has(player, EquipmentSlot.HEAD, ModItems.SUPERBIA_HELMET.get())
                && has(player, EquipmentSlot.CHEST, ModItems.SUPERBIA_CHESTPLATE.get())
                && has(player, EquipmentSlot.LEGS, ModItems.SUPERBIA_LEGGINGS.get())
                && has(player, EquipmentSlot.FEET, ModItems.SUPERBIA_BOOTS.get());
    }

    private static int graceOf(Player player) {
        Integer v = GRACE.get(player.getUUID());
        return v == null ? 0 : v;
    }

    /** 战斗判定：全套，或仍在卸甲宽限期内，且不在破甲窗口。 */
    public static boolean isGuarded(Player player) {
        if (player == null) {
            return false;
        }
        Integer breach = BREACH.get(player.getUUID());
        if (breach != null && breach > 0) {
            return false;
        }
        return isFullSet(player) || graceOf(player) > 0;
    }

    /** 修复目标：最大生命减去「傲慢之剑造成的缺口」。 */
    public static float repairTarget(Player player) {
        Float deficit = DEFICIT.get(player.getUUID());
        float max = player.getMaxHealth();
        if (deficit == null || deficit <= 0.0F) {
            return max;
        }
        return Math.max(0.0F, max - deficit);
    }

    /**
     * 记录一次死亡流程的**最终裁决**（由死亡事件的最后一个监听器调用）。
     *
     * <p>{@code canceled = false} 表示这次死亡真的会提交：立刻清空所有账本，
     * 之后守护层不再介入，重生与实体移除都按原版走。</p>
     */
    public static void recordDeathFate(Player player, boolean canceled) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        if (canceled) {
            DEATH_COMMITTED.remove(id);
            return;
        }
        DEATH_COMMITTED.add(id);
        GRACE.remove(id);
        DEFICIT.remove(id);
        BREACH.remove(id);
        VOID_TICKS.remove(id);
    }

    /** 该玩家的死亡是否已经提交；true 时守护层必须完全放手。 */
    public static boolean isDeathCommitted(Player player) {
        return player != null && DEATH_COMMITTED.contains(player.getUUID());
    }

    /**
     * 傲慢之剑命中穿齐四件套的玩家：直接扣固定血量（不走伤害事件，避免被自己的免伤层取消），
     * 并把这次伤害记进缺口台账。
     *
     * <p><b>门锁</b>：本方法要求 {@code attacker} 此刻**主手或副手确实拿着傲慢之剑**。
     * 这样即使将来把本方法暴露成公共 API，外部代码也无法凭空调用它来绕过盔甲的免伤层。</p>
     *
     * @return 是否真的造成了伤害（调用方不满足条件或目标已死时返回 false）
     */
    public static boolean applySwordHit(Player attacker, Player target) {
        if (attacker == null || target == null || attacker == target) {
            return false;
        }
        if (!holdsSword(attacker)) {
            return false;                   // 没有真正持有傲慢之剑，不承认这次豁免
        }
        float before = target.getHealth();
        if (before <= 0.0F) {
            return false;
        }
        // 同一 tick 只结算一次：挥砍链上存在多个入口（攻击事件、物品命中回调），
        // 每个入口都调一次就会变成一刀数次伤害。
        long gameTime = target.level().getGameTime();
        String key = attacker.getUUID() + "|" + target.getUUID();
        Long last = LAST_SWORD_HIT.get(key);
        if (last != null && last == gameTime) {
            return false;
        }
        LAST_SWORD_HIT.put(key, gameTime);
        if (LAST_SWORD_HIT.size() > 512) {
            LAST_SWORD_HIT.entrySet().removeIf(e -> e.getValue() < gameTime - 2);
        }
        float dealt = Math.min(swordVsArmorDamage(), before);
        boolean lethal = before - dealt <= 0.0F;

        if (lethal) {
            // **先**开破甲窗口，再写 0 血。
            // 顺序很重要：服务端现在会拦截"受保护玩家的 ≤0 写入"（见 MixinLocalHealthClamp），
            // 先开窗口才能让这一刀真的落地；否则会被拦回修复目标，导致自家剑永远杀不死自家甲。
            BREACH.put(target.getUUID(), 40);
            GRACE.remove(target.getUUID());
            DEFICIT.remove(target.getUUID());
            target.setHealth(0.0F);
            // 显式走一次死亡流程。只把血写 0 不够：LivingEntity#baseTick 会在 isDeadOrDying 时
            // 走 tickDeath()，20 tick 后直接 remove(KILLED) —— 不触发 LivingDeathEvent、没有掉落、没有死亡界面。
            if (!target.isRemoved()) {
                target.die(target.damageSources().playerAttack(attacker));
            }
        } else {
            target.setHealth(before - dealt);
            DEFICIT.put(target.getUUID(), DEFICIT.getOrDefault(target.getUUID(), 0.0F) + dealt);
        }
        target.hurtTime = 10;
        return true;
    }

    // ------------------------------------------------------------------ 每 tick
    /**
     * **tick 开头就先修一次血**。
     *
     * <p>为什么不能只在 Post 修：血量被直接改写（不走伤害事件）时，服务端会在同一 tick 稍后
     * 把当前血量同步给客户端。若只等到 Post 才修，客户端会先收到一个"血量 0"的包，
     * 而客户端有一条原版兜底逻辑：只要本地玩家 {@code isDeadOrDying()}，
     * 任何一次"把界面设回游戏内"都会弹出死亡界面（且没有死亡信息）。
     * 之后血量虽然被修回，那个界面不会自己关掉，而重生请求又要求血量 ≤ 0，
     * 于是玩家卡在"界面显示已死、实际没死、点重生没反应"的割裂态。</p>
     *
     * <p>在 Pre 修好之后，{@code ServerPlayer#doTick} 比较血量时已经与上次发送值相同，
     * 客户端根本不会收到 0 —— 死亡界面失去触发条件。Post 仍保留：覆盖在实体 tick
     * 期间（怪物攻击、火焰等）才发生的掉血。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTickPre(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !(player instanceof ServerPlayer)) {
            return;
        }
        repairHealth(player);
    }

    /** 把受保护玩家的血量补到「修复目标」，并清掉可能已经开始累计的死亡计时。 */
    private static void repairHealth(Player player) {
        if (isDeathCommitted(player)) {
            return;                        // 死亡已提交：放手
        }
        if (!isGuarded(player)) {
            return;                        // 未穿齐 / 卸甲宽限过期 / 破甲窗口
        }
        float target = repairTarget(player);
        if (player.getHealth() < target) {
            player.setHealth(target);
            player.deathTime = 0;
        }
    }

    /** 已经因"穿齐傲慢四件套"触发过进度的玩家。 */
    private static final java.util.Set<UUID> FULL_TRACKED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        // 穿齐傲慢四件套 → 触发进度（只在刚穿齐的那一 tick）
        boolean fullSet = isFullSet(player);
        if (fullSet && FULL_TRACKED.add(player.getUUID())) {
            com.superbia.progress.ModCriteria.FULL_SUPERBIA_SET.get().trigger(serverPlayer);
        } else if (!fullSet) {
            FULL_TRACKED.remove(player.getUUID());
        }
        UUID id = player.getUUID();

        // 0) 死亡相关的状态机。
        //    先判"活过来了"：复活或从未死亡时清掉提交标记，否则标记会永久粘住，
        //    守护层从此彻底放手（必须放在下面那个 early-return 之前，否则永远清不到）。
        if (!player.isDeadOrDying()) {
            DEATH_COMMITTED.remove(id);
        } else if (isDeathCommitted(player)) {
            // 死亡已提交且仍处于死亡状态 → 守护层彻底放手。
            // 这里绝不能回血：原版重生要求血量 ≤ 0，把死人的血拉回来会让重生请求被服务端丢弃，
            // 表现为卡在死亡界面、点重生没反应。已经复活的玩家则恢复正常守护。
            GRACE.remove(id);
            DEFICIT.remove(id);
            BREACH.remove(id);
            return;
        }

        // 1) 宽限倒计时
        if (isFullSet(player)) {
            GRACE.put(id, GRACE_TICKS);
        } else {
            Integer grace = GRACE.get(id);
            if (grace != null) {
                if (grace <= 1) {
                    GRACE.remove(id);
                } else {
                    GRACE.put(id, grace - 1);
                }
            }
        }

        // 2) 破甲窗口倒计时
        Integer breach = BREACH.get(id);
        if (breach != null) {
            if (breach <= 1) {
                BREACH.remove(id);
            } else {
                BREACH.put(id, breach - 1);
            }
        }

        // 4) 回血修复（只补到 repairTarget，剑的缺口不会被填平）
        if (!isFullSet(player) && graceOf(player) <= 0) {
            DEFICIT.remove(id);
            return;
        }
        if (BREACH.containsKey(id)) {
            return;
        }
        // 5) 记录最后的安全落脚点（虚空救援用，避免跨维度乱传）
        if (player.onGround()
                && !player.isPassenger()
                && player.getY() > player.level().getMinBuildHeight() + 8
                && player.getY() < player.level().getMaxBuildHeight() - 8) {
            LAST_SAFE.put(id, new SafeSpot(player.level().dimension(),
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot()));
        }

        // 6) 虚空救援：免疫了虚空伤害之后，必须负责把玩家捞出来
        boolean inVoid = player.getY() < player.level().getMinBuildHeight() - 16;
        if (inVoid) {
            int ticks = VOID_TICKS.getOrDefault(id, 0) + 1;
            VOID_TICKS.put(id, ticks);
            if (ticks >= voidRescueTicks()) {
                VOID_TICKS.remove(id);
                rescueFromVoid(player);
            }
        } else if (VOID_TICKS.remove(id) != null) {
            // 已经离开虚空，重置计数
        }

        float target = repairTarget(player);
        if (player.getHealth() < target) {
            // 缺口可以被自然回血填平：血量超过目标时按实际血量重算
            player.setHealth(target);
        } else if (player.getHealth() > target && DEFICIT.containsKey(id)) {
            float rest = Math.max(0.0F, player.getMaxHealth() - player.getHealth());
            if (rest <= 0.01F) {
                DEFICIT.remove(id);
            } else {
                DEFICIT.put(id, rest);
            }
        }

        // 7) 服务端也把受击动画状态清零（客户端由 ClientGuard 逐帧清）。
        // 目的：让服务端状态与“未受击”保持一致，
        // 避免依赖这两个字段的逻辑产生误判。
        // 客户端表现由客户端逐帧处理，这里不涉及。
        if (player.hurtTime != 0) {
            player.hurtTime = 0;
        }
        if (player.hurtDuration != 0) {
            player.hurtDuration = 0;
        }
    }

    /**
     * 把卡在虚空里的玩家拉回来。
     *
     * <p>优先回到**同一维度里最后一次安全落脚点**（而不是出生点），
     * 这样在下界/末地掉进虚空也不会被送回主世界；只有当没有安全点、
     * 或者安全点已不在当前维度时，才退回该维度自己的出生点。</p>
     */
    private static void rescueFromVoid(Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        var level = sp.serverLevel();
        SafeSpot spot = LAST_SAFE.get(sp.getUUID());
        if (spot != null && spot.dim().equals(level.dimension())) {
            sp.teleportTo(level, spot.x(), spot.y() + 1.0D, spot.z(), spot.yaw(), spot.pitch());
            sp.displayClientMessage(Component.literal(
                    "\u00a7b傲慢盔甲：已把你从虚空拉回最后的安全位置"), true);
            return;
        }
        var spawn = level.getSharedSpawnPos();
        int y = level.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                spawn.getX(), spawn.getZ());
        sp.teleportTo(level, spawn.getX() + 0.5D, y + 1.0D, spawn.getZ() + 0.5D,
                sp.getYRot(), sp.getXRot());
        sp.displayClientMessage(Component.literal(
                "\u00a7b傲慢盔甲：已把你从虚空拉回当前维度出生点"), true);
    }

    // ------------------------------------------------------------------ 免伤
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isGuarded(player)) {
            return;
        }
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------ 攻击端隔离
    /**
     * 让"攻击动作"本身打不出去：受保护玩家作为**目标**时，攻击事件在发起阶段就被取消。
     *
     * <p>这一层挡的是伤害管线**之前**的东西——原版近战结算、物品的命中回调、
     * 击退、横扫、附带效果（例如命中点燃）、武器耐久与命中触发的附魔。
     * 某些武器把击杀写在自己的命中回调里（不走伤害事件），正是被这一层挡住，
     * 因为攻击事件一旦取消，原版根本不会再调用那个回调。</p>
     *
     * <p>位置必须在 LOWEST + {@code receiveCanceled}：本模组剑的固定伤害结算在 HIGHEST，
     * 这里若先取消，已取消的事件不再派发给未声明 {@code receiveCanceled} 的监听器，
     * 自家的伤害结算就永远执行不到。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttackBlocked(AttackEntityEvent event) {
        if (!(event.getTarget() instanceof Player victim)) {
            return;
        }
        if (!isGuarded(victim)) {
            return;                       // 未穿齐 / 宽限过期 / 破甲窗口 → 正常挨打
        }
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------ 死亡拦截
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isGuarded(player)) {
            return;
        }
        event.setCanceled(true);
        player.deathTime = 0;
        player.setHealth(repairTarget(player));
    }
}
