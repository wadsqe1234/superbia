package com.superbia.item;

import com.superbia.ModBlocks;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 人造基岩盔甲。
 *
 * <ul>
 *   <li>**任意一件**穿戴后猪灵中立（{@link #makesPiglinsNeutral}）；</li>
 *   <li>**每件 +20% 击退抗性**（四件 = 80%），通过属性修饰符实现，
 *       因此会像原版属性一样**显示在 tooltip 里**；</li>
 *   <li>可以在附魔台上正常附魔（不做任何附魔限制）。</li>
 * </ul>
 */
public class ArtificialBedrockArmorItem extends ArmorItem {
    /** 击退抗性修饰符唯一 ID。 */
    private static final ResourceLocation KNOCKBACK_ID =
            ResourceLocation.fromNamespaceAndPath("superbia", "artificial_bedrock_knockback_resistance");

    public ArtificialBedrockArmorItem(Holder<ArmorMaterial> material, ArmorItem.Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return true;
    }

    /** 铁砧修复材料：人造基岩（显式写出；ArmorMaterial 的 repairIngredient 同样指向它）。 */
    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return repairCandidate.is(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get())
                || super.isValidRepairItem(stack, repairCandidate);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        EquipmentSlot slot = this.getType().getSlot();
        return super.getDefaultAttributeModifiers(stack).withModifierAdded(
                Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(KNOCKBACK_ID, 0.2, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(slot));
    }
}
