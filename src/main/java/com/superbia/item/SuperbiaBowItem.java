package com.superbia.item;

import com.superbia.entity.SuperbiaArrow;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 傲慢之弓（{@code superbia_bow}）。
 *
 * <h2>特性</h2>
 * <ul>
 *   <li><b>拉弓时间与动作速度都与原版一致</b>（20 tick 满弦）；</li>
 *   <li><b>满弦基础伤害 500</b>，并按蓄力比例衰减（沿用原版箭的伤害公式，暴击/力量附魔可继续堆高）；</li>
 *   <li><b>完全不需要箭</b>：不读取也不消耗背包弹药，{@link #use} 与 {@link #releaseUsing} 均已绕过弹药检查；</li>
 *   <li><b>范围伤害</b>：命中实体时，主目标周围 6 格内的敌对生物受同一数值的伤害，主目标自身额外追加两次同数值伤害（见 {@link SuperbiaArrow}）；</li>
 *   <li><b>无视护甲</b>：本弓射出的箭使用 {@code superbia:bow} 伤害类型，该类型加入原版 {@code #minecraft:bypasses_armor} 标签；</li>
 *   <li><b>箭矢外观</b>：冷钢配色、命中方块后不可拾取并在 20 tick 后消失；</li>
 *   <li>弓身（除弓弦外）有白色呼吸闪烁 + 星空叠加；</li>
 *   <li>耐久 2031、`UNBREAKABLE`，附魔台拒绝 / 铁砧可用 / 无光效。</li>
 * </ul>
 *
 * <h2>自动连射</h2>
 * 由 {@code event/BowAutoFire} 负责：按住右键时一旦满弦就立即发射并重新开始蓄力。
 */
public class SuperbiaBowItem extends BowItem {
    /** 满弦所需的 tick 数：与**原版弓一致**（20 tick = 1 秒）。 */
    public static final int FULL_DRAW_TICKS = 20;

    /** 满弦时的箭矢基础伤害（原版箭的伤害还会乘上箭速等；未满弦按蓄力比例衰减）。 */
    private static final double MAX_ARROW_DAMAGE = 500.0D;

    /** 命中实体后的范围伤害半径（格，球面距离，以主目标实体位置为中心）。 */
    public static final double AOE_RADIUS = 6.0D;

    /** 初次直接命中主目标后，额外追加的同伤害次数（只作用于该主目标，不扩散到范围目标）。 */
    public static final int PRIMARY_ECHO_HITS = 2;

    public SuperbiaBowItem(Properties properties) {
        super(properties);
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

    /**
     * 与**原版**同曲线的蓄力计算（原版 {@code BowItem.getPowerForTime} 是 static，无法覆写）。
     * {@link #FULL_DRAW_TICKS} 已回调为 20，因此节奏与普通弓完全一致。
     */
    public static float powerForCharge(int charge) {
        float f = charge / (float) FULL_DRAW_TICKS;
        f = (f * f + f * 2.0F) / 3.0F;
        return f > 1.0F ? 1.0F : f;
    }

    /** 完全不需要背包里有箭：跳过原版 {@code BowItem.use} 的弹药检查。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        InteractionResultHolder<ItemStack> ret = net.neoforged.neoforge.event.EventHooks
                .onArrowNock(stack, level, player, hand, true);
        if (ret != null) {
            return ret;
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** 不需要箭：直接生成一支傲慢之箭（不读取也不消耗背包弹药）。 */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player) || level.isClientSide()) {
            return;
        }
        int charge = this.getUseDuration(stack, player) - timeLeft;
        float power = powerForCharge(charge);
        if (power < 0.1F) {
            return;
        }
        SuperbiaArrow arrow = new SuperbiaArrow(level, player, stack, MAX_ARROW_DAMAGE * power);
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                power * 3.0F, 1.0F);
        if (power >= 1.0F) {
            arrow.setSuperbiaCrit(true);
        }
        level.addFreshEntity(arrow);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F,
                1.0F / (level.random.nextFloat() * 0.4F + 1.2F) + power * 0.5F);
    }
}
