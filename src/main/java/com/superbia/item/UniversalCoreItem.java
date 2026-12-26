package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * 万用工具核心（{@code pride_iron_core}）。
 *
 * <p>蓄力 2 秒后随机生成一件铁制装备并附上"末地城宝箱水平"的附魔（等级 20~40，
 * 全量附魔表，含宝藏与诅咒）。冷却 <b>60 秒</b>。</p>
 */
public class UniversalCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 1200;

    public UniversalCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    /** 工具类：一定带消失诅咒。 */
    private static boolean isTool(ItemStack stack) {
        return stack.is(Items.IRON_SWORD)
                || stack.is(Items.IRON_AXE)
                || stack.is(Items.IRON_PICKAXE)
                || stack.is(Items.IRON_SHOVEL)
                || stack.is(Items.IRON_HOE);
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        ItemStack[] pool = {
                new ItemStack(Items.IRON_SWORD),
                new ItemStack(Items.IRON_AXE),
                new ItemStack(Items.IRON_PICKAXE),
                new ItemStack(Items.IRON_SHOVEL),
                new ItemStack(Items.IRON_HOE),
                new ItemStack(Items.IRON_HELMET),
                new ItemStack(Items.IRON_CHESTPLATE),
                new ItemStack(Items.IRON_LEGGINGS),
                new ItemStack(Items.IRON_BOOTS),
        };
        var random = level.getRandom();
        ItemStack picked = pool[random.nextInt(pool.length)];

        int enchantLevel = 20 + random.nextInt(21);
        EnchantmentHelper.enchantItem(random, picked, enchantLevel,
                level.registryAccess(), java.util.Optional.empty());

        // 定向诅咒：工具必中「消失诅咒」，盔甲必中「绑定诅咒」
        var curses = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var curse = curses.getOrThrow(isTool(picked)
                ? net.minecraft.world.item.enchantment.Enchantments.VANISHING_CURSE
                : net.minecraft.world.item.enchantment.Enchantments.BINDING_CURSE);
        EnchantmentHelper.updateEnchantments(picked,
                mutable -> mutable.set(curse, 1));

        ItemEntity drop = new ItemEntity(level,
                player.getX() + (random.nextDouble() - 0.5) * 1.2,
                player.getY() + 0.4,
                player.getZ() + (random.nextDouble() - 0.5) * 1.2,
                picked);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }
}
