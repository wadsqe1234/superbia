package com.superbia.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * 傲慢之弓（{@code superbia_bow}，名称暂定）。
 *
 * <h2>特性</h2>
 * <ul>
 *   <li><b>拉弓时间与动作速度都与原版一致</b>（20 tick 满弦）；</li>
 *   <li><b>满弦伤害 100</b>，并按蓄力比例线性衰减（半弦约 50，轻拉个位数）；</li>
 *   <li><b>不需要箭</b>：{@link #releaseUsing} 直接生成一支箭，不读取也不消耗背包弹药；</li>
 *   <li><b>命中不留无敌时间</b>：连射时每一发都按完整伤害结算（见 {@code event/StarfallBowArrows}）；</li>
 *   <li><b>命中即爆</b>：箭命中实体或方块后引发一次爆炸，半径与伤害同末影水晶，
 *       但不破坏方块、不点火；</li>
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

    /**
     * 箭上的标记：证明这支箭出自本弓，命中处理（爆炸 / 清除无敌时间）只认这个标记，
     * 普通弓与其他来源的箭不受影响。
     */
    public static final String ARROW_TAG = "superbia_star_bow_arrow";

    /** 满弦时的箭矢基础伤害（原版普通箭约 2~6）；未满弦按蓄力比例线性衰减。 */
    private static final double MAX_ARROW_DAMAGE = 100.0D;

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

    /** 不需要箭：直接生成一支普通箭（不消耗背包）。 */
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
        Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), stack);
        // 打上标记：命中时的爆炸与"不留无敌时间"由 event/StarfallBowArrows 按此标记处理
        arrow.getPersistentData().putBoolean(ARROW_TAG, true);
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                power * 3.0F, 1.0F);
        if (power >= 1.0F) {
            arrow.setCritArrow(true);
        }
        // 伤害随蓄力线性缩放：满弦 100，半弦约 50，轻拉只有个位数
        arrow.setBaseDamage(MAX_ARROW_DAMAGE * power);
        level.addFreshEntity(arrow);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F,
                1.0F / (level.random.nextFloat() * 0.4F + 1.2F) + power * 0.5F);
    }
}
