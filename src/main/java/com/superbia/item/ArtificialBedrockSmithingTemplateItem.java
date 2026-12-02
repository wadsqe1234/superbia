package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.SmithingTemplateItem;

import java.util.List;

/**
 * 锻造模板（人造基岩升级）。
 *
 * <p>继承原版 {@link SmithingTemplateItem}，因此 tooltip 会自动显示与原版下界合金升级模板
 * 同款的三段信息：</p>
 * <pre>
 *   锻造模板
 *   人造基岩升级                 ← upgradeDescription
 *   可应用于：                   ← appliesTo 标题（原版内置文本）
 *     …                          ← appliesTo
 *   所需原材料：                 ← ingredients 标题（原版内置文本）
 *     …                          ← ingredients
 * </pre>
 *
 * <p>同时在锻造台里，基础槽/添加槽的空白图标也会用钻石工具与基岩类图标提示。</p>
 */
public class ArtificialBedrockSmithingTemplateItem extends SmithingTemplateItem {

    /** 基础槽（放钻石装备）的空槽图标：钻石工具 + 四件甲。 */
    private static final List<ResourceLocation> BASE_ICONS = List.of(
            ResourceLocation.withDefaultNamespace("item/empty_slot_sword"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_pickaxe"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_axe"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_shovel"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_hoe"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_helmet"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_chestplate"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_leggings"),
            ResourceLocation.withDefaultNamespace("item/empty_slot_boots")
    );

    /** 添加槽（放人造基岩）的空槽图标：用原版的锭位图标。 */
    private static final List<ResourceLocation> ADDITION_ICONS = List.of(
            ResourceLocation.withDefaultNamespace("item/empty_slot_ingot")
    );

    public ArtificialBedrockSmithingTemplateItem(Properties properties) {
        super(
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.applies_to")
                        .withStyle(ChatFormatting.BLUE),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.ingredients")
                        .withStyle(ChatFormatting.BLUE),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.upgrade")
                        .withStyle(ChatFormatting.GRAY),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.base_slot_description"),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.additions_slot_description"),
                BASE_ICONS,
                ADDITION_ICONS
        );
    }
}
