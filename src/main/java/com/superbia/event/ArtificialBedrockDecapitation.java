package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.Map;

/**
 * 「斩首」：用人造基岩剑 / 斧击杀**有对应头颅物品**的生物时，**100% 掉落头颅**；
 * 击杀玩家则掉落该玩家的头颅。
 *
 * <p>不修改原版战利品表，只在死亡位置额外生成一个头颅物品实体，
 * 因此不会与其它扩展或数据包冲突。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArtificialBedrockDecapitation {
    private ArtificialBedrockDecapitation() {}

    /** 生物 → 头颅物品。 */
    private static final Map<EntityType<?>, net.minecraft.world.item.Item> HEADS = Map.of(
            EntityType.ZOMBIE, Items.ZOMBIE_HEAD,
            EntityType.SKELETON, Items.SKELETON_SKULL,
            EntityType.WITHER_SKELETON, Items.WITHER_SKELETON_SKULL,
            EntityType.CREEPER, Items.CREEPER_HEAD,
            EntityType.ENDER_DRAGON, Items.DRAGON_HEAD,
            EntityType.PIGLIN, Items.PIGLIN_HEAD);

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof Player killer)) {
            return;
        }
        ItemStack weapon = killer.getMainHandItem();
        if (!weapon.is(ModItems.ARTIFICIAL_BEDROCK_SWORD.get())
                && !weapon.is(ModItems.ARTIFICIAL_BEDROCK_AXE.get())) {
            return;
        }
        ItemStack head = headOf(victim);
        if (head.isEmpty()) {
            return;
        }
        ItemEntity drop = new ItemEntity(victim.level(),
                victim.getX(), victim.getY() + 0.2, victim.getZ(), head);
        drop.setDefaultPickUpDelay();
        victim.level().addFreshEntity(drop);
    }

    private static ItemStack headOf(LivingEntity victim) {
        if (victim instanceof Player player) {
            ItemStack skull = new ItemStack(Items.PLAYER_HEAD);
            skull.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
            return skull;
        }
        net.minecraft.world.item.Item item = HEADS.get(victim.getType());
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
}
