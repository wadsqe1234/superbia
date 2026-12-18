package com.superbia.item;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

/**
 * 傲慢盔甲。
 *
 * <p>NeoForge 的默认实现里，{@code makesPiglinsNeutral} 只对
 * <b>材质 == {@code ArmorMaterials.GOLD}</b> 的盔甲返回 true（见
 * {@code IItemExtension#makesPiglinsNeutral} 的字节码）。我们的盔甲用的是自定义材质，
 * 所以这里直接重写成 true：**任意一件**傲慢盔甲穿戴后，猪灵就不会主动攻击，
 * 与金盔甲行为一致。</p>
 *
 * <h2>附魔规则（与傲慢之剑一致）</h2>
 * <ul>
 *   <li>禁止附魔台附魔（{@link #isEnchantable} = false）；</li>
 *   <li>允许铁砧 + 附魔书（{@link #isBookEnchantable} = true）；</li>
 *   <li>附魔后不显示光效（{@link #isFoil} = false）。</li>
 * </ul>
 *
 * <h2>盔甲表面的星空</h2>
 * 贴图**保持原样**（{@code superbia_layer_1/2.png}）。星空是叠在材质之上的一层特效，
 * 由 {@code client/SuperbiaArmorLayer} 用我们自己的着色器绘制（不改材质、不换贴图）。
 */
public class SuperbiaArmorItem extends ArmorItem {
    public SuperbiaArmorItem(Holder<ArmorMaterial> material, ArmorItem.Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return true;
    }

    /**
     * 细雪：与皮革靴一致 —— 穿上傲慢靴后不会陷入细雪（可以在上面行走）。
     *
     * <p>原版判定链是 {@code PowderSnowBlock#canEntityWalkOnPowderSnow} →
     * {@code ItemStack#canWalkOnPowderedSnow} → NeoForge 的
     * {@code IItemExtension#canWalkOnPowderedSnow}，所以只需要在这里返回 true。</p>
     */
    @Override
    public boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
        return this.getType() == ArmorItem.Type.BOOTS;
    }

    /** 傲慢头盔：与戴上雕刻南瓜一致，注视末影人不吸引其仇恨。 */
    @Override
    public boolean isEnderMask(ItemStack stack, Player player, EnderMan endermanEntity) {
        return this.getType() == ArmorItem.Type.HELMET;
    }

    // ------------------------------------------------------------------ 附魔规则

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
}
