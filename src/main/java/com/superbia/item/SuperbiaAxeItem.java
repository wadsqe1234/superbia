package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 生命凋落之斧（{@code superbia_axe}）。
 *
 * <h2>数值</h2>
 * 下界合金斧的数值基底，只换配色；斧刃有白色呼吸闪烁 + 星空叠加。
 *
 * <h2>能力</h2>
 * <ul>
 *   <li><b>瞬间破坏</b>：对 {@link BlockTags#MINEABLE_WITH_AXE} 的方块速度给到 4096，
 *       且无视原版的"需要某种工具等级"限制（与镐一致，只是目标方块类型不同）；</li>
 *   <li><b>一键砍树</b>：开启后砍断 {@link BlockTags#LOGS} 方块会连带整棵树的**原木**
 *       （洪水填充，上限 {@value #MAX_LOGS} 个，不会扩散到其它树）；</li>
 *   <li>手持斧 <b>Shift + 右键</b> 切换砍树模式，状态显示在 tooltip。</li>
 * </ul>
 *
 * <h2>附魔规则</h2>
 * 附魔台拒绝、铁砧可用、无附魔光效。
 */
public class SuperbiaAxeItem extends AxeItem {
    private static final String FELL_KEY = "superbia_tree_fell";
    /** 单次砍树最多连带多少个原木（防止在巨型树上卡服）。 */
    private static final int MAX_LOGS = 256;
    /** 瞬间破坏用的挖掘速度。 */
    private static final float INSTANT_SPEED = 4096.0F;

    public SuperbiaAxeItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    // ------------------------------------------------------------------ 附魔规则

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

    // ------------------------------------------------------------------ 挖掘能力

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return INSTANT_SPEED;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return true;
        }
        return super.isCorrectToolForDrops(stack, state);
    }

    // ------------------------------------------------------------------ 砍树模式开关

    public static boolean isTreeFellOn(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(FELL_KEY);
    }

    private static void setTreeFell(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(FELL_KEY, on));
    }

    /** Shift + 右键（对着空气）。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }
        toggle(level, player, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /** Shift + 右键（对着方块）：优先切换，不触发原版的"去皮"。 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            toggle(context.getLevel(), player, context.getItemInHand());
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        return super.useOn(context);
    }

    private static void toggle(Level level, Player player, ItemStack stack) {
        if (level.isClientSide()) {
            return;
        }
        boolean now = !isTreeFellOn(stack);
        setTreeFell(stack, now);
        player.displayClientMessage(Component.translatable(
                        now ? "item.superbia.superbia_axe.fell.on" : "item.superbia.superbia_axe.fell.off")
                .withStyle(ChatFormatting.YELLOW), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        boolean on = isTreeFellOn(stack);
        tooltip.add(Component.translatable(
                        on ? "item.superbia.superbia_axe.fell.on" : "item.superbia.superbia_axe.fell.off")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.superbia.superbia_axe.fell.hint")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ------------------------------------------------------------------ 一键砍树

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean result = super.mineBlock(stack, level, state, pos, miner);
        if (level.isClientSide() || !(miner instanceof ServerPlayer player)) {
            return result;
        }
        if (!isTreeFellOn(stack) || !state.is(BlockTags.LOGS)) {
            return result;
        }
        fellTree(level, player, pos);
        return result;
    }

    /** 洪水填充：只连带相连的原木，遇到非原木立刻停止。 */
    private static void fellTree(Level level, ServerPlayer player, BlockPos start) {
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        int broken = 0;

        while (!queue.isEmpty() && broken < MAX_LOGS) {
            BlockPos pos = queue.poll();
            BlockState st = level.getBlockState(pos);
            if (!st.is(BlockTags.LOGS)) {
                continue;
            }
            if (!pos.equals(start)) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be == null) {
                    level.destroyBlock(pos, true, player);
                    broken++;
                }
            }
            // 26 邻域（含斜向）：大型橡树的枝干是斜着长的，只走 6 个面方向会断在分叉处。
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos next = pos.offset(dx, dy, dz);
                        if (visited.add(next)) {
                            queue.add(next);
                        }
                    }
                }
            }
        }
    }
}
