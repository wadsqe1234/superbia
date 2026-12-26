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
}
