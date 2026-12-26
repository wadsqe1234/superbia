package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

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
public class SuperbiaAxeItem extends Item {
    private static final String FELL_KEY = "superbia_tree_fell";
    /** 单次砍树最多连带多少个原木（防止在巨型树上卡服）。 */
    private static final int MAX_LOGS = 256;
    /** 瞬间破坏用的挖掘速度。 */
    private static final float INSTANT_SPEED = 4096.0F;

    public SuperbiaAxeItem(Properties properties) {
        super(properties);
    }

    // ------------------------------------------------------------------ 附魔规则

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
        return data != null && data.copyTag().getBooleanOr(FELL_KEY, false);
    }

    private static void setTreeFell(ItemStack stack, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(FELL_KEY, on));
    }

    /** Shift + 右键（对着空气）。 */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }
        toggle(level, player, stack);
        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    /** Shift + 右键（对着方块）：优先切换，不触发原版的"去皮"。 */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player != null && player.isShiftKeyDown()) {
            toggle(context.getLevel(), player, context.getItemInHand());
            return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
        }
        return defaultUseOn(context);
    }

    /**
     * Target AxeItem's default block actions (strip, scrape oxidation, wax off) retained manually,
     * because removing ENCHANTABLE requires this tool to extend Item directly.
     */
    private static InteractionResult defaultUseOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player != null && context.getHand().equals(InteractionHand.MAIN_HAND)
                && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)
                && !player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        Optional<BlockState> newBlock = evaluateNewBlockState(level, pos, player, level.getBlockState(pos), context);
        if (newBlock.isEmpty()) {
            return InteractionResult.PASS;
        }
        ItemStack itemInHand = context.getItemInHand();
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(serverPlayer, pos, itemInHand);
        }
        level.setBlock(pos, newBlock.get(), 11);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, newBlock.get()));
        if (player != null) {
            itemInHand.hurtAndBreak(1, player, context.getHand().asEquipmentSlot());
        }
        return InteractionResult.SUCCESS;
    }

    private static Optional<BlockState> evaluateNewBlockState(Level level, BlockPos pos, Player player,
                                                              BlockState oldState, UseOnContext context) {
        Optional<BlockState> stripped = Optional.ofNullable(oldState.getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP, false));
        if (stripped.isPresent()) {
            level.playSound(player, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1.0F, 1.0F);
            return stripped;
        }
        Optional<BlockState> scraped = Optional.ofNullable(oldState.getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.AXE_SCRAPE, false));
        if (scraped.isPresent()) {
            spawnSoundAndParticle(level, pos, player, oldState, SoundEvents.AXE_SCRAPE, 3005);
            return scraped;
        }
        Optional<BlockState> waxedOff = Optional.ofNullable(oldState.getToolModifiedState(context,
                net.neoforged.neoforge.common.ItemAbilities.AXE_WAX_OFF, false));
        if (waxedOff.isPresent()) {
            spawnSoundAndParticle(level, pos, player, oldState, SoundEvents.AXE_WAX_OFF, 3004);
            return waxedOff;
        }
        return Optional.empty();
    }

    private static void spawnSoundAndParticle(Level level, BlockPos pos, Player player, BlockState oldState,
                                              SoundEvent soundEvent, int particle) {
        level.playSound(player, pos, soundEvent, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.levelEvent(player, particle, pos, 0);
        if (oldState.getBlock() instanceof ChestBlock && oldState.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos neighborPos = ChestBlock.getConnectedBlockPos(pos, oldState);
            level.gameEvent(GameEvent.BLOCK_CHANGE, neighborPos,
                    GameEvent.Context.of(player, level.getBlockState(neighborPos)));
            level.levelEvent(player, particle, neighborPos, 0);
        }
    }

    @Override
    public boolean canPerformAction(net.minecraft.world.item.ItemInstance stack,
                                    net.neoforged.neoforge.common.ItemAbility itemAbility) {
        return net.neoforged.neoforge.common.ItemAbilities.DEFAULT_AXE_ACTIONS.contains(itemAbility);
    }

    private static void toggle(Level level, Player player, ItemStack stack) {
        if (level.isClientSide()) {
            return;
        }
        boolean now = !isTreeFellOn(stack);
        setTreeFell(stack, now);
        player.sendOverlayMessage(Component.translatable(
                        now ? "item.superbia.superbia_axe.fell.on" : "item.superbia.superbia_axe.fell.off")
                .withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        boolean on = isTreeFellOn(stack);
        tooltip.accept(Component.translatable(
                        on ? "item.superbia.superbia_axe.fell.on" : "item.superbia.superbia_axe.fell.off")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.accept(Component.translatable("item.superbia.superbia_axe.fell.hint")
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
