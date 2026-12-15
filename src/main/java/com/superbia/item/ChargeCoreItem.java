package com.superbia.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 所有"核心"类物品的公共基类。
 *
 * <h2>统一规则</h2>
 * <ul>
 *   <li><b>按住右键蓄力 2 秒</b>（{@value #CHARGE_TICKS} tick），蓄力时播放拉弓动画；</li>
 *   <li>蓄满才触发 {@link #activate}，未蓄满松手则什么都不发生；</li>
 *   <li>每种子类自定义冷却时长（{@link #cooldownTicks()}）；</li>
 *   <li>核心本身不消耗；</li>
 *   <li>蓄满触发后，使用者获得 30 秒虚弱 I（代价）。</li>
 * </ul>
 */
public abstract class ChargeCoreItem extends Item {
    /** 蓄力时长：2 秒 = 40 tick。 */
    public static final int CHARGE_TICKS = 40;

    protected ChargeCoreItem(Properties properties) {
        super(properties);
    }

    /** 冷却时长（tick）。 */
    protected abstract int cooldownTicks();

    /** 蓄力完成时执行的效果（只在服务端调用）。 */
    protected abstract void activate(ServerLevel level, Player player, ItemStack stack);

    /** 开始蓄力前的检查；返回 false 则本次不进入蓄力。 */
    protected boolean canStart(Player player, ItemStack stack) {
        return true;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return CHARGE_TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide() && !canStart(player, stack)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide() && entity instanceof Player player && level instanceof ServerLevel serverLevel) {
            activate(serverLevel, player, stack);
            // 统一代价：蓄力完成后 30 秒虚弱 I
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30 * 20, 0));
            player.getCooldowns().addCooldown(this, cooldownTicks());
        }
        return stack;
    }
}
