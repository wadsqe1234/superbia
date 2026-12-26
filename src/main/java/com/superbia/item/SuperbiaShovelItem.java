package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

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
public class SuperbiaShovelItem extends Item {
    private static final String AREA_KEY = "superbia_area_mine";
    /** 平面半径：13x13 → 中心 ±6。 */
    private static final int AREA_RADIUS = 6;
    private static final float INSTANT_SPEED = 4096.0F;

    public SuperbiaShovelItem(Properties properties) {
        super(properties);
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
        return data != null && data.copyTag().getBooleanOr(AREA_KEY, false);
    }

    private static void setAreaMine(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(AREA_KEY, on));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            boolean now = !isAreaMineOn(stack);
            setAreaMine(stack, now);
            player.sendOverlayMessage(Component.translatable(
                            now ? "item.superbia.superbia_shovel.area.on"
                                : "item.superbia.superbia_shovel.area.off")
                    .withStyle(ChatFormatting.YELLOW));
        }
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        boolean on = isAreaMineOn(stack);
        tooltip.accept(Component.translatable(
                        on ? "item.superbia.superbia_shovel.area.on"
                           : "item.superbia.superbia_shovel.area.off")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.accept(Component.translatable("item.superbia.superbia_shovel.area.hint")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    /**
     * The target ShovelItem's default block actions, retained here because this custom tool now
     * extends Item to remove the enchanting-table component. Flatten/douse use the target data map
     * hooks and only damage on the server.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState blockState = level.getBlockState(pos);
        if (context.getClickedFace() == Direction.DOWN) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        BlockState newState = blockState.getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN, false);
        BlockState updatedState = null;
        if (newState != null && level.getBlockState(pos.above()).isAir()) {
            level.playSound(player, pos, SoundEvents.SHOVEL_FLATTEN, SoundSource.BLOCKS, 1.0F, 1.0F);
            updatedState = newState;
        } else if ((updatedState = blockState.getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DOUSE, false)) != null) {
            if (!level.isClientSide()) {
                level.levelEvent(null, 1009, pos, 0);
            }
        }
        if (updatedState == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, updatedState, 11);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, updatedState));
            if (player != null) {
                context.getItemInHand().hurtAndBreak(1, player, context.getHand().asEquipmentSlot());
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean canPerformAction(net.minecraft.world.item.ItemInstance stack,
                                    net.neoforged.neoforge.common.ItemAbility itemAbility) {
        return net.neoforged.neoforge.common.ItemAbilities.DEFAULT_SHOVEL_ACTIONS.contains(itemAbility);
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
