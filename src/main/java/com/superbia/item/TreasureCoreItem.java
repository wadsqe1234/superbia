package com.superbia.item;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * 华丽宝藏核心（{@code pride_diamond_core}）。
 *
 * <p>蓄力 2 秒后从**试炼密室·不祥宝库**战利品表
 * （{@code TRIAL_CHAMBERS_REWARD_OMINOUS}）抽取一次，掉落物全部出现在玩家脚下。
 * 冷却 <b>240 秒</b>。</p>
 */
public class TreasureCoreItem extends ChargeCoreItem {
    public static final int COOLDOWN_TICKS = 4800;

    public TreasureCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    protected int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    protected void activate(ServerLevel level, Player player, ItemStack stack) {
        ResourceKey<LootTable> key = BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS;
        LootTable table = level.getServer().reloadableRegistries().getLootTable(key);

        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(0.0F)
                .create(LootContextParamSets.COMMAND);

        table.getRandomItems(params, dropped -> {
            ItemEntity entity = new ItemEntity(level,
                    player.getX(), player.getY() + 0.5, player.getZ(), dropped);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
        });
    }
}
