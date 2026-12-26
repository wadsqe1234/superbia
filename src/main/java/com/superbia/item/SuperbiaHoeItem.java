package com.superbia.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * 绿洲再临之锄（{@code superbia_hoe}）。
 *
 * <h2>数值</h2>
 * 下界合金锄的数值基底，只换配色；锄刃有白色呼吸闪烁 + 星空叠加。
 *
 * <h2>能力</h2>
 * <ul>
 *   <li><b>瞬间破坏</b>：对 {@link BlockTags#MINEABLE_WITH_HOE} 的方块速度为 4096，
 *       并绕过工具等级限制（与其它工具一致，不含范围挖掘）；</li>
 *   <li><b>催生</b>：手持锄对准作物/树苗 <b>Shift + 右键</b>，直接把它们催到成熟
 *       （内部按骨粉语义反复调用 {@link BonemealableBlock#performBonemeal}，不消耗骨粉）；
 *       对非催生目标不做任何事（不会误耕地）。</li>
 * </ul>
 *
 * <h2>附魔规则</h2>
 * 附魔台拒绝、铁砧可用、无附魔光效。
 */
public class SuperbiaHoeItem extends Item {
    private static final float INSTANT_SPEED = 4096.0F;
    /** 单次催生的最大迭代次数（作物需要多级成长，树苗一次即可）。 */
    private static final int MAX_GROWTH_STEPS = 32;

    public SuperbiaHoeItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_HOE)) {
            return INSTANT_SPEED;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_HOE)) {
            return true;
        }
        return super.isCorrectToolForDrops(stack, state);
    }

    // ------------------------------------------------------------------ 催生

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player && player.isShiftKeyDown()) {
            Level level = context.getLevel();
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            return grow(level, context.getClickedPos());
        }
        // Target HoeItem's default tilling, retained because this subclass extends Item.
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState toolModifiedState = level.getBlockState(pos).getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.HOE_TILL, false);
        if (toolModifiedState == null || !HoeItem.onlyIfAirAbove(context)) {
            return InteractionResult.PASS;
        }
        level.playSound(context.getPlayer(), pos, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (!level.isClientSide()) {
            level.setBlock(pos, toolModifiedState, 11);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos,
                    GameEvent.Context.of(context.getPlayer(), toolModifiedState));
            if (context.getPlayer() != null) {
                context.getItemInHand().hurtAndBreak(1, context.getPlayer(), context.getHand().asEquipmentSlot());
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean canPerformAction(net.minecraft.world.item.ItemInstance stack,
                                    net.neoforged.neoforge.common.ItemAbility itemAbility) {
        return net.neoforged.neoforge.common.ItemAbilities.DEFAULT_HOE_ACTIONS.contains(itemAbility);
    }

    /** 反复施加"骨粉语义"，直到不再可催生。 */
    private static InteractionResult grow(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        int applied = 0;
        for (int i = 0; i < MAX_GROWTH_STEPS; i++) {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BonemealableBlock growable)) {
                break;
            }
            if (!growable.isValidBonemealTarget(level, pos, state)) {
                break;
            }
            growable.performBonemeal(serverLevel, serverLevel.getRandom(), pos, state);
            applied++;
        }
        if (applied == 0) {
            return InteractionResult.PASS;      // 不是作物/树苗 → 不做任何事
        }
        level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }
}
