package com.superbia.item;

import com.superbia.entity.ThrownBlackhole;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 微型人造黑洞（{@code tiny_artificial_blackhole}）的可投掷形态。
 *
 * <p>右键即像雪球一样扔出；命中方块/生物后展开成 {@link com.superbia.entity.BlackHole}，
 * 牵引 16 格内的生物 5 秒。创造模式不消耗物品，生存模式每次消耗 1 个。</p>
 */
public class TinyBlackholeItem extends Item {
    /** 投掷冷却：10 秒 = 200 tick。 */
    public static final int COOLDOWN_TICKS = 200;

    public TinyBlackholeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL,
                0.6F, 0.6F / (level.random.nextFloat() * 0.4F + 0.8F));

        if (!level.isClientSide()) {
            ThrownBlackhole thrown = new ThrownBlackhole(level, player);
            thrown.setItem(stack.copyWithCount(1));
            thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.6F, 0.8F);
            level.addFreshEntity(thrown);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        // 冷却：创造模式也给（防止刷一堆黑洞），10 秒内不能再扔
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
