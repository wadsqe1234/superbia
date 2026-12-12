package com.superbia;

import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 人造基岩工具等级：钻石工具的一切特性 + **耐久 3 倍**（1561 × 3 = 4683）+ **附魔性 20**。
 *
 * <p>能挖下哪些方块沿用钻石（{@code Tiers.DIAMOND#getIncorrectBlocksForDrops()}），
 * 所以"需要钻石镐"的方块（如人造基岩本身）也能挖。</p>
 */
public final class ModTiers {
    private ModTiers() {}

    public static final Tier ARTIFICIAL_BEDROCK = new Tier() {
        @Override
        public int getUses() {
            return Tiers.DIAMOND.getUses() * 3;                 // 4683
        }

        @Override
        public float getSpeed() {
            // 略高于下界合金（9.0）
            return 9.5F;
        }

        @Override
        public float getAttackDamageBonus() {
            return Tiers.DIAMOND.getAttackDamageBonus();        // 2.0
        }

        @Override
        public net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> getIncorrectBlocksForDrops() {
            // ★ 与下界合金工具相同：能挖下界合金能挖的一切（继承追加的挖掘需求同样满足）
            return Tiers.NETHERITE.getIncorrectBlocksForDrops();
        }

        @Override
        public int getEnchantmentValue() {
            return 20;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
        }
    };
}
