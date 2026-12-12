package com.superbia.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.Optional;

/**
 * 附魔流转核心（{@code pride_lapis_core}）。
 *
 * <h2>使用条件</h2>
 * <b>副手栏必须持有一件可被附魔台附魔的物品</b>，且：
 * <ul>
 *   <li>该物品可以放在附魔台上被附魔（{@link ItemStack#isEnchantable()}）；</li>
 *   <li>当前**没有任何附魔**（{@link EnchantmentHelper#hasAnyEnchantments}）；</li>
 *   <li>不是书（书本身不可被附魔台附魔，已经被上一条排除）。</li>
 * </ul>
 * 不满足时右键会提示"无可用附魔物品"，且不会进入蓄力。
 *
 * <h2>效果</h2>
 * 蓄力 2 秒后，对副手物品进行一次**等同于 30 级附魔台**的随机附魔。
 * 附魔候选表限定为 {@link EnchantmentTags#IN_ENCHANTING_TABLE}，
 * 因此**不会出现宝藏附魔**（诅咒附魔仍可能出现，与原版附魔台一致）。
 * 冷却 <b>240 秒</b>，核心不消耗，副手物品也不消耗。
 */
public class EnchantCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 4800;
    /** 等同于 30 级附魔台。 */
    private static final int ENCHANT_LEVEL = 30;

    public EnchantCoreItem(Properties properties) {
        super(properties);
    }

    /**
     * 常驻原版附魔光效（enchantment glint）。
     *
     * <p>附魔书上那种流动的光泽来自渲染层的 glint，不是贴图里的逐帧动画；
     * {@link net.minecraft.world.item.Item#isFoil} 返回 {@code true} 就能套用
     * 完全相同的效果，颜色也由原版 shader 决定，不额外占用贴图色阶。</p>
     *
     * <p>对比：{@code SuperbiaSwordItem} 把这个方法覆写成 {@code false} 来
     * <b>隐藏</b>附魔光效，这里的用途正好相反。</p>
     */
    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected boolean canStart(Player player, ItemStack stack) {
        if (isValidTarget(player.getOffhandItem())) {
            return true;
        }
        player.displayClientMessage(
                Component.translatable("item.superbia.pride_lapis_core.no_target"), true);
        return false;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        ItemStack target = player.getOffhandItem();
        if (!isValidTarget(target)) {
            return;
        }
        var enchantments = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(EnchantmentTags.IN_ENCHANTING_TABLE);
        EnchantmentHelper.enchantItem(level.random, target, ENCHANT_LEVEL,
                level.registryAccess(), Optional.of(enchantments));
    }

    private static boolean isValidTarget(ItemStack stack) {
        return !stack.isEmpty()
                && stack.isEnchantable()
                && !EnchantmentHelper.hasAnyEnchantments(stack);
    }
}
