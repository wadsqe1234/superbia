package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.research.ResearchManager;
import com.superbia.research.ResearchObjective;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 研发系统的事件入口：把游戏行为翻译成研发目标进度。
 *
 * <p>所有统计都在服务端进行，只对 {@link ServerPlayer} 生效。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ResearchEvents {
    private ResearchEvents() {}

    /** 击杀指定生物。 */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        ServerPlayer player = null;
        if (event.getSource().getEntity() instanceof ServerPlayer direct) {
            player = direct;
        } else if (event.getEntity().getLastHurtByMob() instanceof ServerPlayer recent
                && event.getEntity().tickCount - event.getEntity().getLastHurtByMobTimestamp() < 100) {
            // 回退：最近 5 秒内被该玩家攻击过（覆盖无伤害来源的特殊击杀）
            player = recent;
        }
        if (player == null) {
            return;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        ResearchManager.progress(player, ResearchObjective.Kind.KILL,
                obj -> obj.target().map(type::equals).orElse(false), 1);
    }

    /** 拾取物品（收集）。 */
    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getOriginalStack();
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        int count = stack.getCount();
        ResearchManager.progress(player, ResearchObjective.Kind.COLLECT,
                obj -> obj.target().map(item::equals).orElse(false), count);
    }

    /** 合成物品。 */
    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(crafted.getItem());
        int count = Math.max(1, crafted.getCount());
        ResearchManager.progress(player, ResearchObjective.Kind.CRAFT,
                obj -> obj.target().map(item::equals).orElse(false), count);
    }

    /** 放置方块。 */
    @SubscribeEvent
    public static void onPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        BlockState state = event.getPlacedBlock();
        ResourceLocation block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        ResearchManager.progress(player, ResearchObjective.Kind.PLACE_BLOCK,
                obj -> obj.target().map(block::equals).orElse(false), 1);
    }

    /** 破坏方块。 */
    @SubscribeEvent
    public static void onBroken(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation block = BuiltInRegistries.BLOCK.getKey(event.getState().getBlock());
        ResearchManager.progress(player, ResearchObjective.Kind.BREAK_BLOCK,
                obj -> obj.target().map(block::equals).orElse(false), 1);
    }

    /** 彻底用坏物品（耐久归零被销毁）。 */
    @SubscribeEvent
    public static void onItemDestroyed(net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack broken = event.getOriginal();
        ResearchManager.progress(player, ResearchObjective.Kind.BREAK_ITEM,
                objective -> objective.matchesItem(broken), 1);
    }

    /** 使用物品（右键）。 */
    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        ResearchManager.progress(player, ResearchObjective.Kind.USE_ITEM,
                obj -> obj.target().map(item::equals).orElse(false), 1);
    }

    /** 首次到达维度。 */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ResourceLocation dim = event.getTo().location();
        ResearchManager.progress(player, ResearchObjective.Kind.DIMENSION,
                obj -> obj.target().map(dim::equals).orElse(false), 1);
    }
}
