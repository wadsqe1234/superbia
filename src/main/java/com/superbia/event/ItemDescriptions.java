package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Localized gray italic item descriptions. Migrated as a staged map covering exactly the items
 * already registered on the 26 line; entries return as their owning items migrate.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ItemDescriptions {
    private ItemDescriptions() {}

    /** Lazy: item holders may not be bound when this class is first touched. */
    private static Map<Item, String> KEYS;

    private static void put(Map<Item, String> map, Item item, String id) {
        if (item != null) {
            map.put(item, "item.superbia." + id + ".desc");
        }
    }

    private static Map<Item, String> keys() {
        if (KEYS == null) {
            Map<Item, String> map = new HashMap<>();
            build(map);
            KEYS = map;
        }
        return KEYS;
    }

    private static void build(Map<Item, String> map) {
        // Functional blocks / storage currently migrated.
        put(map, ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get(), "pride_crafting_table");
        put(map, ModBlocks.PRIDE_COMPRESSOR_ITEM.get(), "pride_matter_compressor");
        put(map, ModBlocks.DARK_MATTER_LAB_ITEM.get(), "dark_matter_lab");
        put(map, ModBlocks.ORIGIN_ANALYST_ITEM.get(), "pride_origin_analyst");
        put(map, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), "artificial_blackhole_drive");

        // Raw materials / finished materials.
        put(map, ModItems.SUPERBIA_INGOT.get(), "superbia_ingot");
        put(map, ModItems.UNSTABLE_SUPERBIA_INGOT.get(), "unstable_superbia_ingot");
        put(map, ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get(), "artificial_bedrock");
        put(map, ModItems.TINY_BLACKHOLE.get(), "tiny_artificial_blackhole");
        put(map, ModItems.VIRTUAL_UNIVERSE.get(), "virtual_universe");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER.get(), "artificial_dark_matter");
        put(map, ModItems.GALAXY_IN_JAR.get(), "galaxy_in_jar");
        put(map, ModItems.SUPERBIA_NUGGET.get(), "superbia_nugget");
        put(map, ModBlocks.SUPERBIA_BLOCK_ITEM.get(), "superbia_block");
        put(map, ModItems.ADVANCED_UNDYING_TOTEM.get(), "advanced_undying_totem");

        // Nine charge cores.
        put(map, ModItems.PRIDE_COPPER_CORE.get(), "pride_copper_core");
        put(map, ModItems.PRIDE_IRON_CORE.get(), "pride_iron_core");
        put(map, ModItems.PRIDE_GOLD_CORE.get(), "pride_gold_core");
        put(map, ModItems.PRIDE_DIAMOND_CORE.get(), "pride_diamond_core");
        put(map, ModItems.PRIDE_EMERALD_CORE.get(), "pride_emerald_core");
        put(map, ModItems.PRIDE_NETHERITE_CORE.get(), "pride_netherite_core");
        put(map, ModItems.PRIDE_COAL_CORE.get(), "pride_coal_core");
        put(map, ModItems.PRIDE_REDSTONE_CORE.get(), "pride_redstone_core");
        put(map, ModItems.PRIDE_LAPIS_CORE.get(), "pride_lapis_core");

        // Migrated Pride tools and both armor sets.
        put(map, ModItems.SUPERBIA_PICKAXE.get(), "superbia_pickaxe");
        put(map, ModItems.SUPERBIA_AXE.get(), "superbia_axe");
        put(map, ModItems.SUPERBIA_SHOVEL.get(), "superbia_shovel");
        put(map, ModItems.SUPERBIA_HOE.get(), "superbia_hoe");
        put(map, ModItems.SUPERBIA_HELMET.get(), "superbia_helmet");
        put(map, ModItems.SUPERBIA_CHESTPLATE.get(), "superbia_chestplate");
        put(map, ModItems.SUPERBIA_LEGGINGS.get(), "superbia_leggings");
        put(map, ModItems.SUPERBIA_BOOTS.get(), "superbia_boots");

        // Migrated artificial bedrock weapons/tools and armor; shield remains the dark-matter placeholder.
        put(map, ModItems.ARTIFICIAL_BEDROCK_SWORD.get(), "artificial_bedrock_sword");
        put(map, ModItems.ARTIFICIAL_BEDROCK_PICKAXE.get(), "artificial_bedrock_pickaxe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_AXE.get(), "artificial_bedrock_axe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_SHOVEL.get(), "artificial_bedrock_shovel");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HOE.get(), "artificial_bedrock_hoe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HELMET.get(), "artificial_bedrock_helmet");
        put(map, ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get(), "artificial_bedrock_chestplate");
        put(map, ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get(), "artificial_bedrock_leggings");
        put(map, ModItems.ARTIFICIAL_BEDROCK_BOOTS.get(), "artificial_bedrock_boots");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get(), "artificial_dark_matter_shield");
    }

    public static boolean hasDescription(ItemStack stack) {
        return !stack.isEmpty() && keys().containsKey(stack.getItem());
    }

    /** Manual insertion helper retained for tools that place descriptions above their mode hints. */
    public static void addDescription(ItemStack stack, List<Component> tooltip) {
        String key = stack.isEmpty() ? null : keys().get(stack.getItem());
        if (key != null) {
            tooltip.addAll(describedLines(key));
        }
    }

    private static List<Component> describedLines(String key) {
        String translated = Component.translatable(key).getString();
        List<Component> lines = new ArrayList<>();
        for (String part : translated.split("\\r?\\n", -1)) {
            lines.add(Component.literal(part)
                    .withStyle(ChatFormatting.DARK_GRAY)
                    .withStyle(ChatFormatting.ITALIC));
        }
        return lines;
    }

    /** Add non-tool descriptions at index 1, directly after the item name. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        String key = keys().get(stack.getItem());
        if (key == null) {
            return;
        }
        List<Component> lines = event.getToolTip();
        List<Component> described = describedLines(key);
        lines.addAll(lines.isEmpty() ? 0 : 1, described);
    }
}
