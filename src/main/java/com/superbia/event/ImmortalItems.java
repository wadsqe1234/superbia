package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * 让本模组的**核心装备**（剑 + 四件套）的掉落物形态不可摧毁、也不会消失。
 *
 * 处理两种情况：
 *   1. 玩家丢弃 / 死亡掉落 / 容器被破坏 → 新生成的 {@link ItemEntity}；
 *   2. 从存档加载（重启时已在地上的掉落物）。
 *
 * 手段（NeoForge 的原版扩展，无需自定义实体类）：
 *   * {@code setUnlimitedLifetime()}：取消 5 分钟自动消失；
 *   * {@code setInvulnerable(true)}：免疫岩浆、火焰、爆炸、仙人掌。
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
        if (isImmortal(stack)) {
            // 永不消失 + 免疫岩浆/火焰/爆炸/仙人掌
            item.setUnlimitedLifetime();
            item.setInvulnerable(true);
        } else if (isInvulnerableOnly(stack)) {
            // 只免疫销毁，仍会正常到时间消失
            item.setInvulnerable(true);
        }
    }

    /** 永不消失 + 不可摧毁：核心装备与最根本的材料。 */
    private static boolean isImmortal(net.minecraft.world.item.ItemStack stack) {
        return stack.is(ModItems.SUPERBIA_SWORD.get())
                || stack.is(ModItems.SUPERBIA_BOW.get())
                || stack.is(ModItems.SUPERBIA_PICKAXE.get())
                || stack.is(ModItems.SUPERBIA_AXE.get())
                || stack.is(ModItems.SUPERBIA_SHOVEL.get())
                || stack.is(ModItems.SUPERBIA_HOE.get())
                || stack.is(ModItems.SUPERBIA_HELMET.get())
                || stack.is(ModItems.SUPERBIA_CHESTPLATE.get())
                || stack.is(ModItems.SUPERBIA_LEGGINGS.get())
                || stack.is(ModItems.SUPERBIA_BOOTS.get())
                // 根本材料：太虚本源之锭 / 不稳定星辰物质锭 / 罐中星系 / 虚拟宇宙
                || stack.is(ModItems.SUPERBIA_INGOT.get())
                || stack.is(ModItems.UNSTABLE_SUPERBIA_INGOT.get())
                || stack.is(ModItems.GALAXY_IN_JAR.get())
                || stack.is(ModItems.VIRTUAL_UNIVERSE.get())
                // 锭的粒/块形态同样永恒
                || stack.is(ModItems.SUPERBIA_NUGGET.get())
                || stack.is(ModBlocks.SUPERBIA_BLOCK_ITEM.get());
    }

    /** 只免疫销毁、仍会正常消失：人造基岩（它是方块材料，掉一地不该永久留存）。 */
    private static boolean isInvulnerableOnly(net.minecraft.world.item.ItemStack stack) {
        return stack.is(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get())
                // 人造基岩系列装备：只免疫销毁，仍会正常消失
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_SWORD.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_PICKAXE.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_AXE.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_SHOVEL.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_HOE.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_BOW.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_HELMET.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get())
                || stack.is(ModItems.ARTIFICIAL_BEDROCK_BOOTS.get());
    }
}
