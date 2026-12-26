package com.superbia.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
    private static final List<Identifier> BASE_ICONS = List.of(
            Identifier.withDefaultNamespace("container/slot/sword"),
            Identifier.withDefaultNamespace("container/slot/pickaxe"),
            Identifier.withDefaultNamespace("container/slot/axe"),
            Identifier.withDefaultNamespace("container/slot/shovel"),
            Identifier.withDefaultNamespace("container/slot/hoe"),
            Identifier.withDefaultNamespace("container/slot/helmet"),
            Identifier.withDefaultNamespace("container/slot/chestplate"),
            Identifier.withDefaultNamespace("container/slot/leggings"),
            Identifier.withDefaultNamespace("container/slot/boots")
    );

    /** 添加槽（放人造基岩）的空槽图标：用原版的锭位图标。 */
    private static final List<Identifier> ADDITION_ICONS = List.of(
            Identifier.withDefaultNamespace("container/slot/ingot")
    );

    public ArtificialBedrockSmithingTemplateItem(Properties properties) {
        super(
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.applies_to")
                        .withStyle(ChatFormatting.BLUE),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.ingredients")
                        .withStyle(ChatFormatting.BLUE),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.base_slot_description"),
                Component.translatable("item.superbia.artificial_bedrock_smithing_template.additions_slot_description"),
                BASE_ICONS,
                ADDITION_ICONS,
                properties
        );
    }
}
