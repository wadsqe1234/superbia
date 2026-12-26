package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 人造基岩盔甲的效果。
 *
 * <p>（击退抗性由 {@code item/ArtificialBedrockArmorItem} 的属性修饰符提供：每件 +20%，
 * 会像原版属性一样显示在 tooltip 上。）</p>
 *
 * <h2>套装①：单次伤害上限 5 点</h2>
 * 凡是"能被护甲值削减"的伤害（不含 {@code #minecraft:bypasses_armor}），
 * 单次最多只造成 5 点伤害。
 *
 * <h2>套装②：立即灭火</h2>
 * 穿齐四件时，只要不是在火里/岩浆里站着，着火状态会立刻被清除。
 *
 * <p>猪灵中立由 {@code item/ArtificialBedrockArmorItem#makesPiglinsNeutral}（任意一件）负责。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArtificialBedrockSet {
    private ArtificialBedrockSet() {}

    /** 套装单次伤害上限（点）。 */
    private static final float DAMAGE_CAP = 5.0F;

    public static int pieces(Player player) {
        int n = 0;
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.ARTIFICIAL_BEDROCK_HELMET.get())) n++;
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())) n++;
        if (player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get())) n++;
        if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.ARTIFICIAL_BEDROCK_BOOTS.get())) n++;
        return n;
    }

    public static boolean isFullSet(Player player) {
        return pieces(player) >= 4;
    }

    /** 已经因"穿齐"触发过进度的玩家（避免每 tick 重复触发）。 */
    private static final java.util.Set<java.util.UUID> FULL_TRACKED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 穿齐/脱下一件时维护状态，并在"刚穿齐"的那一刻触发进度。 */
    private static void trackFullSet(Player player) {
        java.util.UUID id = player.getUUID();
        boolean full = isFullSet(player);
        if (full && FULL_TRACKED.add(id) && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            com.superbia.progress.ModCriteria.FULL_BEDROCK_SET.get().trigger(sp);
        } else if (!full) {
            FULL_TRACKED.remove(id);
        }
    }

    /**
     * 套装：**限制最终伤害**（护甲/附魔全部结算之后）单次最多 5 点。
     *
     * <p>放在 {@link LivingDamageEvent.Pre} 而不是 {@code LivingIncomingDamageEvent}：
     * 后者是原始伤害，在那里封顶会导致 5 点再被护甲削减 90% 以上，
     * 实际承受远低于 5（TNT 贴身只掉 1 点）。这里封的是**实际要扣的血量**。</p>
     */
    @SubscribeEvent
    public static void onFinalDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        if (!isFullSet(player)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)) {
            return;                                  // 穿甲伤害不受此上限影响
        }
        if (event.getNewDamage() > DAMAGE_CAP) {
            event.setNewDamage(DAMAGE_CAP);
        }
    }

    /** 套装：离开火源/岩浆便立即灭火。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        trackFullSet(player);
        if (!isFullSet(player)) {
            return;
        }
        if (player.getRemainingFireTicks() <= 0) {
            return;
        }
        boolean inFire = player.isInLava()
                || player.getBlockStateOn().is(BlockTags.FIRE)
                || player.getBlockStateOn().is(BlockTags.CAMPFIRES);
        if (!inFire) {
            player.clearFire();
        }
    }

    public static boolean isPiece(ItemStack stack) {
        return stack.is(ModItems.ARTIFICIAL_BEDROCK_HELMET.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_BOOTS.get());
    }
}
