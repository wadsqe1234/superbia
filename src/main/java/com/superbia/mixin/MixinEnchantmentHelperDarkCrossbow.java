package com.superbia.mixin;

import com.google.common.collect.Lists;
import com.superbia.item.DarkMatterCrossbowItem;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantable;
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
 * Enchanting-table selection for the dark-matter crossbow. Mirrors the target 26.1.2
 * EnchantmentHelper.selectEnchantment algorithm (ENCHANTABLE component, weighted instance weight,
 * results.getLast) but keeps only the Multishot/Piercing pair as an allowed mutual exclusion.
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
        Enchantable enchantable = stack.get(DataComponents.ENCHANTABLE);
        if (enchantable == null) {
            cir.setReturnValue(chosen);
            return;
        }
        int enchantValue = enchantable.value();
        int level = cost + 1 + random.nextInt(enchantValue / 4 + 1) + random.nextInt(enchantValue / 4 + 1);
        float factor = (random.nextFloat() + random.nextFloat() - 1.0F) * 0.15F;
        level = Mth.clamp(Math.round((float) level + (float) level * factor), 1, Integer.MAX_VALUE);
        List<EnchantmentInstance> available = EnchantmentHelper.getAvailableEnchantmentResults(level, stack, candidateStream);
        if (!available.isEmpty()) {
            WeightedRandom.getRandomItem(random, available, EnchantmentInstance::weight).ifPresent(chosen::add);
            while (random.nextInt(50) <= level) {
                if (!chosen.isEmpty()) {
                    EnchantmentInstance last = chosen.getLast();
                    available.removeIf(candidate -> !Enchantment.areCompatible(last.enchantment(), candidate.enchantment())
                            && !DarkMatterCrossbowItem.isMultishotPiercingPair(last.enchantment(), candidate.enchantment()));
                }
                if (available.isEmpty()) {
                    break;
                }
                WeightedRandom.getRandomItem(random, available, EnchantmentInstance::weight).ifPresent(chosen::add);
                level /= 2;
            }
        }
        cir.setReturnValue(chosen);
    }
}
