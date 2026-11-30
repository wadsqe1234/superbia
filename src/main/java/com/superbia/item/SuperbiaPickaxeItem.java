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
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 地壳崩坏之镐（{@code superbia_pickaxe}）。
 *
 * <h2>数值</h2>
 * 与下界合金镐完全一致（挖掘等级/速度/耐久 2031），只换配色；
 * 镐头另有一层星空叠加渲染（与傲慢之剑同一套管线）。
 *
 * <h2>范围挖掘</h2>
 * <ul>
 *   <li>以被挖方块为中心，沿**玩家视线主轴**（X/Y/Z 中绝对值最大的那一轴）切一个 **13×13 的平面**；</li>
 *   <li>只作用于 {@link BlockTags#MINEABLE_WITH_PICKAXE} 的方块，且要求当前镐是正确工具；</li>
 *   <li>跳过带方块实体的方块（箱子、我们的四台机器等），避免破坏容器；</li>
 *   <li>手持镐 **Shift + 右键** 切换开关，状态显示在 tooltip 上。</li>
 * </ul>
 *
 * <h2>附魔规则（与剑/甲一致）</h2>
 * 附魔台拒绝、铁砧可用、无附魔光效。
 */
public class SuperbiaPickaxeItem extends PickaxeItem {
    /** 状态存在物品自带的 CUSTOM_DATA 里，不额外注册组件类型。 */
    private static final String AREA_KEY = "superbia_area_mine";
    /** 平面半径：13x13 → 中心 ±6。 */
    private static final int AREA_RADIUS = 6;
    /** 瞬间破坏用的挖掘速度（原版破坏时长 ≈ 硬度 × 1.5 / 速度）。 */
    private static final float INSTANT_SPEED = 4096.0F;

    public SuperbiaPickaxeItem(Tier tier, Properties properties) {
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

    /**
     * 挖掘速度：对 {@link BlockTags#MINEABLE_WITH_PICKAXE} 的方块返回极大值 → **瞬间破坏**。
     *
     * <p>原版破坏时长 ≈ {@code 硬度 × 1.5 / 速度}（正确工具时），速度给到 4096 后
     * 连黑曜石（硬度 50）都只要约 0.02 秒，即"一碰到就碎"。</p>
     */
    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return INSTANT_SPEED;
        }
        return super.getDestroySpeed(stack, state);
    }

    /**
     * 挖掘等级：1.21 里没有"数字等级"，是否掉落由 {@code Tool} 组件的规则
     * （{@code #needs_stone_tool} / {@code #needs_iron_tool} / {@code #needs_diamond_tool} 等标签）决定。
     *
     * <p>这里对所有镐可挖方块直接返回 true → **不论原版要求什么工具等级都能挖下并掉落**
     * （包括别的模组用 {@code needs_*_tool} 标签限制的方块）。</p>
     */
    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return true;
        }
        return super.isCorrectToolForDrops(stack, state);
    }

    // ------------------------------------------------------------------ 开关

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
                            now ? "item.superbia.superbia_pickaxe.area.on"
                                : "item.superbia.superbia_pickaxe.area.off")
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
                        on ? "item.superbia.superbia_pickaxe.area.on"
                           : "item.superbia.superbia_pickaxe.area.off")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.superbia.superbia_pickaxe.area.hint")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    // ------------------------------------------------------------------ 范围挖掘

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        boolean result = super.mineBlock(stack, level, state, pos, miner);
        if (level.isClientSide() || !(miner instanceof ServerPlayer player)) {
            return result;
        }
        if (!isAreaMineOn(stack) || !state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            return result;
        }
        breakPlane(level, player, pos, stack);
        return result;
    }

    /** 沿视线主轴切出的 13×13 平面。 */
    private static void breakPlane(Level level, ServerPlayer player, BlockPos center, ItemStack stack) {
        Direction.Axis axis = dominantAxis(player.getLookAngle());
        for (int a = -AREA_RADIUS; a <= AREA_RADIUS; a++) {
            for (int b = -AREA_RADIUS; b <= AREA_RADIUS; b++) {
                BlockPos target = offset(center, axis, a, b);
                if (target.equals(center)) {
                    continue;                       // 中心方块已由原版流程破坏
                }
                BlockState targetState = level.getBlockState(target);
                if (targetState.isAir() || !targetState.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
                    continue;
                }
                if (!stack.isCorrectToolForDrops(targetState)) {
                    continue;                       // 需要更高等级工具的方块不动
                }
                BlockEntity be = level.getBlockEntity(target);
                if (be != null) {
                    continue;                       // 跳过容器/机器，避免破坏方块实体
                }
                level.destroyBlock(target, true, player);
            }
        }
    }

    /** 视线方向绝对值最大的轴（决定平面朝向）。 */
    private static Direction.Axis dominantAxis(Vec3 look) {
        double ax = Math.abs(look.x);
        double ay = Math.abs(look.y);
        double az = Math.abs(look.z);
        if (ay >= ax && ay >= az) {
            return Direction.Axis.Y;
        }
        return ax >= az ? Direction.Axis.X : Direction.Axis.Z;
    }

    /** 在指定轴的平面上偏移：a/b 对应另外两个轴。 */
    private static BlockPos offset(BlockPos center, Direction.Axis axis, int a, int b) {
        return switch (axis) {
            case Y -> center.offset(a, 0, b);        // 水平面
            case X -> center.offset(0, a, b);        // 竖直面（YZ）
            case Z -> center.offset(a, b, 0);        // 竖直面（XY）
        };
    }
}
