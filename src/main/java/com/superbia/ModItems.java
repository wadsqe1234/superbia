package com.superbia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line item registry, migrated incrementally from the 1.21.1 definitions.
 * Uses the target's specialized {@link DeferredRegister.Items}: it assigns the required registry id
 * to Item.Properties before construction. The remaining tools, armor, ranged weapons, machine
 * items and creative tab are added once their owning classes are migrated.
 */
public final class ModItems {
    private ModItems() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Superbia.MODID);

    /** 创造模式页签；当前只列出已完成迁移且已注册的物品，后续随迁移补齐其余条目。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Superbia.MODID);

    public static final DeferredItem<Item> SUPERBIA_INGOT = ITEMS.registerSimpleItem(
            "superbia_ingot", props -> props.rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_ingot")
                                    .withStyle(ChatFormatting.RED)));

    /** 太虚本源之粒：锭的 1/9 形态（9 粒 ↔ 1 锭）。 */
    public static final DeferredItem<Item> SUPERBIA_NUGGET = ITEMS.registerSimpleItem(
            "superbia_nugget", props -> props.rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_nugget")
                                    .withStyle(ChatFormatting.RED)));

    /** 不稳定傲慢锭：由九核心配方产出。 */
    public static final DeferredItem<Item> UNSTABLE_SUPERBIA_INGOT = ITEMS.registerSimpleItem(
            "unstable_superbia_ingot", props -> props.rarity(Rarity.EPIC).fireResistant());

    /** 罐中星系：高阶材料。 */
    public static final DeferredItem<Item> GALAXY_IN_JAR = ITEMS.registerSimpleItem(
            "galaxy_in_jar", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 人造暗物质：暗物质实验室的产物。 */
    public static final DeferredItem<Item> ARTIFICIAL_DARK_MATTER = ITEMS.registerSimpleItem(
            "artificial_dark_matter", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 微宇宙容器：高层材料。 */
    public static final DeferredItem<Item> VIRTUAL_UNIVERSE = ITEMS.registerSimpleItem(
            "virtual_universe", props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 改良型不死图腾。 */
    public static final DeferredItem<Item> ADVANCED_UNDYING_TOTEM = ITEMS.registerSimpleItem(
            "advanced_undying_totem", props -> props.stacksTo(1).rarity(Rarity.EPIC));

    /** 人造基岩锻造模板。 */
    public static final DeferredItem<Item> ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE = ITEMS.registerItem(
            "artificial_bedrock_smithing_template", com.superbia.item.ArtificialBedrockSmithingTemplateItem::new,
            props -> props.rarity(Rarity.EPIC).fireResistant());

    // Nine charge cores. Their ids, rarities and fire resistance match the upstream definitions.
    public static final DeferredItem<Item> PRIDE_COPPER_CORE = ITEMS.registerItem(
            "pride_copper_core", com.superbia.item.LightningCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_IRON_CORE = ITEMS.registerItem(
            "pride_iron_core", com.superbia.item.UniversalCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_GOLD_CORE = ITEMS.registerItem(
            "pride_gold_core", com.superbia.item.WealthCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_DIAMOND_CORE = ITEMS.registerItem(
            "pride_diamond_core", com.superbia.item.TreasureCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_EMERALD_CORE = ITEMS.registerItem(
            "pride_emerald_core", com.superbia.item.VillagerCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_NETHERITE_CORE = ITEMS.registerItem(
            "pride_netherite_core", com.superbia.item.MemoryCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_COAL_CORE = ITEMS.registerItem(
            "pride_coal_core", com.superbia.item.SmeltingCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_REDSTONE_CORE = ITEMS.registerItem(
            "pride_redstone_core", com.superbia.item.InspirationCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    public static final DeferredItem<Item> PRIDE_LAPIS_CORE = ITEMS.registerItem(
            "pride_lapis_core", com.superbia.item.EnchantCoreItem::new,
            props -> props.fireResistant().rarity(Rarity.EPIC));

    /** 人造黑洞驱动器：单格存储盘句柄（内容存于世界数据，按盘 UUID 索引）。 */
    public static final DeferredItem<com.superbia.item.ArtificialBlackholeDriveItem> ARTIFICIAL_BLACKHOLE_DRIVE =
            ITEMS.registerItem("artificial_blackhole_drive", com.superbia.item.ArtificialBlackholeDriveItem::new,
                    props -> props.rarity(Rarity.EPIC).stacksTo(1).fireResistant()
                            .component(DataComponents.ITEM_NAME,
                                    Component.translatable("item.superbia.artificial_blackhole_drive")
                                            .withStyle(ChatFormatting.RED)));

    /** 暗物质能量护盾：EPIC、耐久336、无限耐久且隐藏该组件提示、空旗帜纹样。 */
    public static final DeferredItem<com.superbia.item.DarkMatterShieldItem> ARTIFICIAL_DARK_MATTER_SHIELD =
            ITEMS.registerItem("artificial_dark_matter_shield", com.superbia.item.DarkMatterShieldItem::new,
                    props -> props.rarity(Rarity.EPIC).durability(336)
                            .component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    TooltipDisplay.DEFAULT.withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = CREATIVE_TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.superbia"))
                    .icon(() -> new ItemStack(SUPERBIA_INGOT.get()))
                    .displayItems((params, output) -> {
                        // Functional items migrated so far.
                        output.accept(ARTIFICIAL_BLACKHOLE_DRIVE.get());
                        // Raw materials and the nine charge cores.
                        output.accept(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get());
                        output.accept(ARTIFICIAL_DARK_MATTER.get());
                        output.accept(PRIDE_COPPER_CORE.get());
                        output.accept(PRIDE_IRON_CORE.get());
                        output.accept(PRIDE_GOLD_CORE.get());
                        output.accept(PRIDE_DIAMOND_CORE.get());
                        output.accept(PRIDE_EMERALD_CORE.get());
                        output.accept(PRIDE_NETHERITE_CORE.get());
                        output.accept(PRIDE_COAL_CORE.get());
                        output.accept(PRIDE_REDSTONE_CORE.get());
                        output.accept(PRIDE_LAPIS_CORE.get());
                        output.accept(GALAXY_IN_JAR.get());
                        output.accept(VIRTUAL_UNIVERSE.get());
                        output.accept(UNSTABLE_SUPERBIA_INGOT.get());
                        output.accept(SUPERBIA_INGOT.get());
                        output.accept(SUPERBIA_NUGGET.get());
                        output.accept(ModBlocks.SUPERBIA_BLOCK_ITEM.get());
                        output.accept(ADVANCED_UNDYING_TOTEM.get());
                        // Migrated smithing template and dark-matter shield.
                        output.accept(ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE.get());
                        output.accept(ARTIFICIAL_DARK_MATTER_SHIELD.get());
                    })
                    .build());
}
