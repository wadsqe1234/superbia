package com.superbia.mixin;

import com.google.common.collect.Lists;
import com.superbia.item.DarkMatterCrossbowItem;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.Util;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.stream.Stream;

/**
 * 暗物质强化弩在附魔台上无视多重射击与穿透的互斥。
 *
 * <p>原版 {@code EnchantmentHelper.selectEnchantment} 在随机挑选额外附魔时用
 * {@code filterCompatibleEnchantments}（内部 {@code Enchantment.areCompatible}）剔除互斥项；
 * 这里对该方法 HEAD 拦截：仅当待附魔物品是暗物质强化弩时复刻同一套随机流程，但保留（多重射击、穿透）这一对候选；
 * 其它物品直接放行原方法，完全不受影响。</p>
 */
@Mixin(EnchantmentHelper.class)
public abstract class MixinEnchantmentHelperDarkCrossbow {

    @Inject(method = "selectEnchantment", at = @At("HEAD"), cancellable = true)
    private static void superbia$selectEnchantmentForDarkMatterCrossbow(RandomSource random, ItemStack stack, int cost,
                                                                         Stream<Holder<Enchantment>> candidateStream,
                                                                         CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
        if (!(stack.getItem() instanceof DarkMatterCrossbowItem)) {
            return;
        }
        List<EnchantmentInstance> chosen = Lists.newArrayList();
        int enchantValue = stack.getEnchantmentValue();
        if (enchantValue <= 0) {
            cir.setReturnValue(chosen);
            return;
        }
        int level = cost + 1 + random.nextInt(enchantValue / 4 + 1) + random.nextInt(enchantValue / 4 + 1);
        float factor = (random.nextFloat() + random.nextFloat() - 1.0F) * 0.15F;
        level = Mth.clamp(Math.round((float) level + (float) level * factor), 1, Integer.MAX_VALUE);
        List<EnchantmentInstance> available = EnchantmentHelper.getAvailableEnchantmentResults(level, stack, candidateStream);
        if (!available.isEmpty()) {
            WeightedRandom.getRandomItem(random, available).ifPresent(chosen::add);
            while (random.nextInt(50) <= level) {
                if (!chosen.isEmpty()) {
                    EnchantmentInstance last = Util.lastOf(chosen);
                    available.removeIf(candidate -> !Enchantment.areCompatible(last.enchantment, candidate.enchantment)
                            && !DarkMatterCrossbowItem.isMultishotPiercingPair(last.enchantment, candidate.enchantment));
                }
                if (available.isEmpty()) {
                    break;
                }
                WeightedRandom.getRandomItem(random, available).ifPresent(chosen::add);
                level /= 2;
            }
        }
        cir.setReturnValue(chosen);
    }
}
