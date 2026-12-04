package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.research.ResearchManager;
import com.superbia.research.ResearchObjective;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 需要"随时间累计"的研发目标：
 * 持有物品、到达高度、所在群系、穿戴行走距离、物品耐久消耗、望远镜观察。
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ResearchTickEvents {
    private ResearchTickEvents() {}

    /** 上一 tick 的位置（用于行走距离）。 */
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    /** 上一 tick 的装备耐久总和（用于耐久消耗）。 */
    private static final Map<UUID, Long> LAST_DURABILITY = new HashMap<>();
    /** 望远镜连续观察同一实体的 tick 数。 */
    private static final Map<UUID, Integer> OBSERVE_TICKS = new HashMap<>();
    private static final Map<UUID, ResourceLocation> OBSERVE_TARGET = new HashMap<>();
    /** 望远镜观察方块的连续 tick 数与目标方块。 */
    private static final Map<UUID, Integer> BLOCK_OBSERVE_TICKS = new HashMap<>();
    private static final Map<UUID, ResourceLocation> BLOCK_OBSERVE_TARGET = new HashMap<>();

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
            return;
        }
        UUID id = player.getUUID();

        // 1) 持有物品：每秒检查一次
        if (player.tickCount % 20 == 0) {
            checkInventory(player);
        }

        // 2) 高度
        int y = (int) Math.floor(player.getY());
        ResearchManager.progress(player, ResearchObjective.Kind.HEIGHT,
                obj -> y >= obj.min() && y <= obj.max(), 1);

        // 3) 生物群系：每秒检查一次
        if (player.tickCount % 20 == 0 && player.level() instanceof ServerLevel serverLevel) {
            ResourceLocation biome = serverLevel.getBiome(player.blockPosition())
                    .unwrapKey().map(k -> k.location()).orElse(null);
            if (biome != null) {
                ResearchManager.progress(player, ResearchObjective.Kind.BIOME,
                        obj -> obj.target().map(biome::equals).orElse(false), 1);
            }
        }

        // 4) 穿戴行走距离（只统计水平位移，避免摔落刷进度）
        Vec3 last = LAST_POS.put(id, player.position());
        if (last != null) {
            double dx = player.getX() - last.x;
            double dz = player.getZ() - last.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            // 传送过滤：单 tick 位移超过 1.6 格，或远超当前速度（velocity）都视为传送
            double speed = player.getDeltaMovement().horizontalDistance();
            boolean teleport = distance > 1.6 || distance > speed * 3.0 + 0.4;
            if (distance > 0.01 && !teleport) {
                ResearchManager.progress(player, ResearchObjective.Kind.WALK_EQUIPPED,
                        obj -> wears(player, obj) && matchesMovement(player, obj.movement()),
                        (int) Math.round(distance));
            }
        }

        // 5) 装备耐久消耗（对比上一 tick 的总耐久）
        long durability = totalDurability(player);
        Long previous = LAST_DURABILITY.put(id, durability);
        if (previous != null && previous > durability) {
            ResearchManager.progress(player, ResearchObjective.Kind.DEPLETE_DURABILITY,
                    obj -> true, (int) (previous - durability));
        }

        // 6) 望远镜观察（实体 / 方块）
        updateObservation(player);
        updateBlockObservation(player);
    }

    private static void checkInventory(ServerPlayer player) {
        ResearchManager.progress(player, ResearchObjective.Kind.HAVE_ITEM,
                objective -> countMatching(player, objective) >= Math.max(1, objective.count()), 1);
        // 集齐一组物品（每种各 N 个）
        ResearchManager.progress(player, ResearchObjective.Kind.HAVE_ALL,
                objective -> hasAll(player, objective), 1);
    }

    /** 目标列出的每种物品是否都持有足够的数量。 */
    private static boolean hasAll(ServerPlayer player, ResearchObjective objective) {
        if (objective.items().isEmpty()) {
            return false;
        }
        int need = Math.max(1, objective.count());
        for (var id : objective.items()) {
            int total = 0;
            for (ItemStack stack : player.getInventory().items) {
                if (!stack.isEmpty() && matchesId(id, stack)) {
                    total += stack.getCount();
                }
            }
            for (ItemStack stack : player.getInventory().armor) {
                if (!stack.isEmpty() && matchesId(id, stack)) {
                    total += stack.getCount();
                }
            }
            for (ItemStack stack : player.getInventory().offhand) {
                if (!stack.isEmpty() && matchesId(id, stack)) {
                    total += stack.getCount();
                }
            }
            if (total < need) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesId(ResourceLocation id, ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id);
    }

    /** 背包 + 盔甲 + 副手中匹配该目标的物品总数（支持标签）。 */
    private static int countMatching(ServerPlayer player, ResearchObjective objective) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && objective.matchesItem(stack)) {
                total += stack.getCount();
            }
        }
        for (ItemStack stack : player.getInventory().armor) {
            if (!stack.isEmpty() && objective.matchesItem(stack)) {
                total += stack.getCount();
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (!stack.isEmpty() && objective.matchesItem(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 是否穿戴了目标要求的装备（require_all 时要求全部）。 */
    private static boolean wears(ServerPlayer player, ResearchObjective objective) {
        List<ResourceLocation> items = objective.items();
        if (items.isEmpty()) {
            return false;
        }
        int matches = 0;
        for (ResourceLocation itemId : items) {
            var item = BuiltInRegistries.ITEM.get(itemId);
            boolean worn = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(item)
                    || player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(item)
                    || player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(item)
                    || player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(item)
                    || player.getMainHandItem().is(item)
                    || player.getOffhandItem().is(item);
            if (worn) {
                matches++;
            }
        }
        return objective.requireAll() ? matches == items.size() : matches > 0;
    }

    /** 玩家所有物品的剩余耐久总和（用于检测耐久消耗）。 */
    private static long totalDurability(ServerPlayer player) {
        long total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                total += stack.getMaxDamage() - stack.getDamageValue();
            }
        }
        for (ItemStack stack : player.getInventory().armor) {
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                total += stack.getMaxDamage() - stack.getDamageValue();
            }
        }
        return total;
    }

    /** 判断当前运动方式是否匹配目标要求。 */
    private static boolean matchesMovement(ServerPlayer player, ResearchObjective.Movement movement) {
        return switch (movement) {
            case ANY -> true;
            case WALK -> player.onGround() && !player.isSprinting() && !player.getAbilities().flying
                    && !player.isFallFlying();
            case SPRINT -> player.onGround() && player.isSprinting();
            case FLY -> player.getAbilities().flying || player.isFallFlying();
            case SWIM -> player.isSwimming() || player.isInWater();
        };
    }

    /** 望远镜对准实体累计观察（时长由目标里的 seconds 决定，默认 1 秒 = 1 次）。 */
    private static void updateObservation(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!player.isUsingItem() || !player.getUseItem().is(Items.SPYGLASS)) {
            OBSERVE_TICKS.remove(id);
            OBSERVE_TARGET.remove(id);
            return;
        }
        Entity target = raycastEntity(player, 64.0);
        if (target == null) {
            OBSERVE_TICKS.remove(id);
            OBSERVE_TARGET.remove(id);
            return;
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        ResourceLocation previous = OBSERVE_TARGET.put(id, type);
        int ticks = previous != null && previous.equals(type) ? OBSERVE_TICKS.getOrDefault(id, 0) + 1 : 1;
        final int observed = ticks;
        boolean[] matched = {false};
        ResearchManager.progress(player, ResearchObjective.Kind.OBSERVE, obj -> {
            boolean ok = obj.target().map(type::equals).orElse(false)
                    && observed >= Math.max(1, (int) Math.round(obj.seconds() * 20.0));
            if (ok) {
                matched[0] = true;
            }
            return ok;
        }, 1);
        OBSERVE_TICKS.put(id, matched[0] ? 0 : ticks);
    }

    /** 望远镜对准指定方块持续观察（时长由目标里 seconds 决定）。 */
    private static void updateBlockObservation(ServerPlayer player) {
        java.util.UUID id = player.getUUID();
        if (!player.isUsingItem() || !player.getUseItem().is(Items.SPYGLASS)) {
            BLOCK_OBSERVE_TICKS.remove(id);
            BLOCK_OBSERVE_TARGET.remove(id);
            return;
        }
        var hit = player.pick(64.0, 1.0F, false);
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BLOCK_OBSERVE_TICKS.remove(id);
            BLOCK_OBSERVE_TARGET.remove(id);
            return;
        }
        ResourceLocation block = BuiltInRegistries.BLOCK.getKey(
                player.level().getBlockState(((net.minecraft.world.phys.BlockHitResult) hit).getBlockPos()).getBlock());
        ResourceLocation previous = BLOCK_OBSERVE_TARGET.put(id, block);
        int ticks = previous != null && previous.equals(block)
                ? BLOCK_OBSERVE_TICKS.getOrDefault(id, 0) + 1 : 1;
        final int observed = ticks;
        boolean[] matched = {false};
        ResearchManager.progress(player, ResearchObjective.Kind.OBSERVE_BLOCK, obj -> {
            boolean ok = obj.target().map(block::equals).orElse(false)
                    && observed >= Math.max(1, (int) Math.round(obj.seconds() * 20.0));
            if (ok) {
                matched[0] = true;
            }
            return ok;
        }, 1);
        BLOCK_OBSERVE_TICKS.put(id, matched[0] ? 0 : ticks);
    }

    /** 取视线前方最近的实体。 */
    private static Entity raycastEntity(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                player, eye, end, box,
                e -> e instanceof LivingEntity && e != player, range * range);
        return hit == null ? null : hit.getEntity();
    }
}
