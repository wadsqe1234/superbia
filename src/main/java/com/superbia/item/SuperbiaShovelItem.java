package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 大地重塑之铲（{@code superbia_shovel}）。
 *
 * <p>下界合金铲的数值基底，只换配色；铲头有白色呼吸闪烁 + 星空叠加。</p>
 *
 * <h2>能力</h2>
 * 与镐/斧一致：对 {@link BlockTags#MINEABLE_WITH_SHOVEL} 的方块**瞬间破坏**，
 * 且无视原版的工具等级限制。
 *
 * <h2>附魔规则</h2>
 * 附魔台拒绝、铁砧可用、无附魔光效。
 */
public class SuperbiaShovelItem extends ShovelItem {
    private static final String AREA_KEY = "superbia_area_mine";
    /** 平面半径：13x13 → 中心 ±6。 */
    private static final int AREA_RADIUS = 6;
    private static final float INSTANT_SPEED = 4096.0F;

    public SuperbiaShovelItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return true;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return INSTANT_SPEED;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return true;
        }
        return super.isCorrectToolForDrops(stack, state);
    }

    // ------------------------------------------------------------------ 范围挖掘开关

    public static boolean isAreaMineOn(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(AREA_KEY);
    }

    private static void setAreaMine(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(AREA_KEY, on));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide()) {
            boolean now = !isAreaMineOn(stack);
            setAreaMine(stack, now);
            player.displayClientMessage(Component.translatable(
                            now ? "item.superbia.superbia_shovel.area.on"
                                : "item.superbia.superbia_shovel.area.off")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        boolean on = isAreaMineOn(stack);
        tooltip.add(Component.translatable(
                        on ? "item.superbia.superbia_shovel.area.on"
                           : "item.superbia.superbia_shovel.area.off")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.superbia.superbia_shovel.area.hint")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ------------------------------------------------------------------ 范围挖掘

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean result = super.mineBlock(stack, level, state, pos, miner);
        if (level.isClientSide() || !(miner instanceof ServerPlayer player)) {
            return result;
        }
        if (!isAreaMineOn(stack) || !state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return result;
        }
        breakPlane(level, player, pos, stack);
        return result;
    }

    private static void breakPlane(Level level, ServerPlayer player, BlockPos center, ItemStack stack) {
        Direction.Axis axis = dominantAxis(player.getLookAngle());
        for (int a = -AREA_RADIUS; a <= AREA_RADIUS; a++) {
            for (int b = -AREA_RADIUS; b <= AREA_RADIUS; b++) {
                BlockPos target = offset(center, axis, a, b);
                if (target.equals(center)) {
                    continue;
                }
                BlockState targetState = level.getBlockState(target);
                if (targetState.isAir() || !targetState.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
                    continue;
                }
                if (!stack.isCorrectToolForDrops(targetState)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(target);
                if (be != null) {
                    continue;
                }
                level.destroyBlock(target, true, player);
            }
        }
    }

    private static Direction.Axis dominantAxis(Vec3 look) {
        double ax = Math.abs(look.x);
        double ay = Math.abs(look.y);
        double az = Math.abs(look.z);
        if (ay >= ax && ay >= az) {
            return Direction.Axis.Y;
        }
        return ax >= az ? Direction.Axis.X : Direction.Axis.Z;
    }

    private static BlockPos offset(BlockPos center, Direction.Axis axis, int a, int b) {
        return switch (axis) {
            case Y -> center.offset(a, 0, b);
            case X -> center.offset(0, a, b);
            case Z -> center.offset(a, b, 0);
        };
    }
}
