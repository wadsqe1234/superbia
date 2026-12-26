package com.superbia;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Superbia 26-line item registry, migrated incrementally from the 1.21.1 definitions.
 * Only plain material/finished items are present in this batch; tools, armor, cores,
 * storage devices and the creative tab are added here once their classes are migrated.
 */
public final class ModItems {
    private ModItems() {}

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Superbia.MODID);

    public static final DeferredHolder<Item, Item> SUPERBIA_INGOT = ITEMS.register(
            "superbia_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_ingot")
                                    .withStyle(ChatFormatting.RED))));

    /** 太虚本源之粒：锭的 1/9 形态（9 粒 ↔ 1 锭）。 */
    public static final DeferredHolder<Item, Item> SUPERBIA_NUGGET = ITEMS.register(
            "superbia_nugget",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.ITEM_NAME,
                            Component.translatable("item.superbia.superbia_nugget")
                                    .withStyle(ChatFormatting.RED))));

    /** 不稳定傲慢锭：由九核心配方产出。 */
    public static final DeferredHolder<Item, Item> UNSTABLE_SUPERBIA_INGOT = ITEMS.register(
            "unstable_superbia_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    /** 罐中星系：高阶材料。 */
    public static final DeferredHolder<Item, Item> GALAXY_IN_JAR = ITEMS.register(
            "galaxy_in_jar",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 人造暗物质：暗物质实验室的产物。 */
    public static final DeferredHolder<Item, Item> ARTIFICIAL_DARK_MATTER = ITEMS.register(
            "artificial_dark_matter",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 微宇宙容器：高层材料。 */
    public static final DeferredHolder<Item, Item> VIRTUAL_UNIVERSE = ITEMS.register(
            "virtual_universe",
            () -> new Item(new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 改良型不死图腾。 */
    public static final DeferredHolder<Item, Item> ADVANCED_UNDYING_TOTEM = ITEMS.register(
            "advanced_undying_totem",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    /** 人造基岩锻造模板。 */
    public static final DeferredHolder<Item, Item> ARTIFICIAL_BEDROCK_SMITHING_TEMPLATE = ITEMS.register(
            "artificial_bedrock_smithing_template",
            () -> new com.superbia.item.ArtificialBedrockSmithingTemplateItem(
                    new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    // Nine charge cores. Their ids, rarities and fire resistance match the upstream definitions.
    public static final DeferredHolder<Item, Item> PRIDE_COPPER_CORE = ITEMS.register(
            "pride_copper_core",
            () -> new com.superbia.item.LightningCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_IRON_CORE = ITEMS.register(
            "pride_iron_core",
            () -> new com.superbia.item.UniversalCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_GOLD_CORE = ITEMS.register(
            "pride_gold_core",
            () -> new com.superbia.item.WealthCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_DIAMOND_CORE = ITEMS.register(
            "pride_diamond_core",
            () -> new com.superbia.item.TreasureCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_EMERALD_CORE = ITEMS.register(
            "pride_emerald_core",
            () -> new com.superbia.item.VillagerCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_NETHERITE_CORE = ITEMS.register(
            "pride_netherite_core",
            () -> new com.superbia.item.MemoryCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_COAL_CORE = ITEMS.register(
            "pride_coal_core",
            () -> new com.superbia.item.SmeltingCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_REDSTONE_CORE = ITEMS.register(
            "pride_redstone_core",
            () -> new com.superbia.item.InspirationCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    public static final DeferredHolder<Item, Item> PRIDE_LAPIS_CORE = ITEMS.register(
            "pride_lapis_core",
            () -> new com.superbia.item.EnchantCoreItem(
                    new Item.Properties().fireResistant().rarity(Rarity.EPIC)));

    /** 人造黑洞驱动器：单格存储盘句柄（内容存于世界数据，按盘 UUID 索引）。 */
    public static final DeferredHolder<Item, com.superbia.item.ArtificialBlackholeDriveItem> ARTIFICIAL_BLACKHOLE_DRIVE =
            ITEMS.register("artificial_blackhole_drive",
                    () -> new com.superbia.item.ArtificialBlackholeDriveItem(
                            new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant()
                                    .component(DataComponents.ITEM_NAME,
                                            Component.translatable("item.superbia.artificial_blackhole_drive")
                                                    .withStyle(ChatFormatting.RED))));

    /** 暗物质能量护盾：EPIC、耐久336、无限耐久且隐藏该组件提示、空旗帜纹样。 */
    public static final DeferredHolder<Item, com.superbia.item.DarkMatterShieldItem> ARTIFICIAL_DARK_MATTER_SHIELD =
            ITEMS.register("artificial_dark_matter_shield",
                    () -> new com.superbia.item.DarkMatterShieldItem(new Item.Properties()
                            .rarity(Rarity.EPIC)
                            .durability(336)
                            .component(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE)
                            .component(DataComponents.TOOLTIP_DISPLAY,
                                    net.minecraft.world.item.component.TooltipDisplay.DEFAULT
                                            .withHidden(DataComponents.UNBREAKABLE, true))
                            .component(DataComponents.BANNER_PATTERNS,
                                    net.minecraft.world.level.block.entity.BannerPatternLayers.EMPTY)));
}
