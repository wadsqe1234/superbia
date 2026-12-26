package com.superbia.item;

import com.superbia.entity.DarkMatterArrow;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 暗物质强化弩。
 *
 * <ul>
 *   <li><b>无需弹药</b>：装填时不读取玩家背包，也不消耗任何物品；释放时始终为自己的
 *       {@link DarkMatterArrow}。背包里的药水箭、烟花火箭等特殊弹药不会被接收或消耗。</li>
 *   <li>装填时长、快速装填、多重射击、耐久/附魔台规则等沿用原版弩流程；
 *       多重射击数量在装填时按 {@link EnchantmentHelper#processProjectileCount} 结算并记入
 *       {@code CHARGED_PROJECTILES} 的占位列表（始终是普通箭的占位物品，所以装填外观永远是“已装箭”）。</li>
 *   <li>多重射击 + 穿透的冲突只对这把弩放行：见 {@code MixinAnvilMenuDarkCrossbow} 与
 *       {@code MixinEnchantmentHelperDarkCrossbow}。</li>
 * </ul>
 */
public class DarkMatterCrossbowItem extends CrossbowItem {
    private static final float ARROW_POWER = 3.15F;
    private static final float INACCURACY = 1.0F;

    /** 装填音效进度标记（CrossbowItem 里同名字段是 private，这里单独维护一份）。 */
    private boolean superbiaStartSoundPlayed = false;
    private boolean superbiaMidLoadSoundPlayed = false;

    public DarkMatterCrossbowItem(Properties properties) {
        super(properties);
    }

    /** 不读取/不接受任何背包弹药：真正的弹药物品只由 {@link #createProjectile} 生成。 */
    @Override
    public Predicate<ItemStack> getAllSupportedProjectiles() {
        return stack -> false;
    }

    @Override
    public Predicate<ItemStack> getSupportedHeldProjectiles() {
        return stack -> false;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null && !charged.isEmpty()) {
            this.performShooting(level, player, hand, stack, ARROW_POWER, INACCURACY, null);
            return InteractionResult.CONSUME;
        }
        // 与 CrossbowItem.use 的区别：不再检查 player.getProjectile(stack)，没有弹药也能开始装填。
        this.superbiaStartSoundPlayed = false;
        this.superbiaMidLoadSoundPlayed = false;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide()) {
            return;
        }
        float progress = (float) (stack.getUseDuration(entity) - remaining)
                / (float) getChargeDuration(stack, entity);
        if (progress < 0.2F) {
            this.superbiaStartSoundPlayed = false;
            this.superbiaMidLoadSoundPlayed = false;
        }
        if (progress >= 0.2F && !this.superbiaStartSoundPlayed) {
            this.superbiaStartSoundPlayed = true;
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.CROSSBOW_LOADING_START, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        if (progress >= 0.5F && !this.superbiaMidLoadSoundPlayed) {
            this.superbiaMidLoadSoundPlayed = true;
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.CROSSBOW_LOADING_MIDDLE, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        if (progress >= 1.0F && !isCharged(stack)) {
            // Target 26 CrossbowItem loads during onUseTick rather than releaseUsing. Preserve
            // the custom no-ammo rule: only write ordinary-arrow placeholders for shot count.
            int count = level instanceof ServerLevel serverLevel
                    ? EnchantmentHelper.processProjectileCount(serverLevel, stack, entity, 1)
                    : 1;
            count = Math.max(1, count);
            List<ItemStack> markers = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                markers.add(new ItemStack(Items.ARROW));
            }
            stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(markers));
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.CROSSBOW_LOADING_END, entity.getSoundSource(),
                    1.0F, 1.0F / (level.getRandom().nextFloat() * 0.5F + 1.0F) + 0.2F);
        }
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        int used = this.getUseDuration(stack, entity) - timeLeft;
        // Loading happened at full charge in onUseTick; release only confirms a charged shot.
        return used >= getChargeDuration(stack, entity) && isCharged(stack);
    }

    @Override
    protected Projectile createProjectile(Level level, LivingEntity shooter, ItemStack weaponStack,
                                          ItemStack ammoStack, boolean crit) {
        // 完全忽略 ammoStack（占位普通箭或任何外部传入的弹药），始终生成自己的箭。
        DarkMatterArrow arrow = new DarkMatterArrow(level, shooter, weaponStack);
        // CrossbowItem.performShooting 传入的 crit = shooter instanceof Player，与原版玩家弩箭的暴击标记一致。
        arrow.setDarkMatterCrit(crit);
        return arrow;
    }

    /** 是否为（多重射击、穿透）这一对互斥附魔；顺序无关。 */
    public static boolean isMultishotPiercingPair(Holder<Enchantment> first, Holder<Enchantment> second) {
        return (first.is(Enchantments.MULTISHOT) && second.is(Enchantments.PIERCING))
                || (first.is(Enchantments.PIERCING) && second.is(Enchantments.MULTISHOT));
    }
}
