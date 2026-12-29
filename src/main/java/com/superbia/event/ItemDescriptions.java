package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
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
 * 物品描述（tooltip 里紧跟名称的灰色斜体行），语言键统一为 {@code item.superbia.<id>.desc}。
 *
 * <p>与原 1.21.1 线 {@code event/ItemDescriptions} 的 55 条映射逐项对齐（全部物品：功能方块、人造黑洞系列、
 * 材料、九种核心、傲慢武器/工具/盔甲、人造基岩工具/盔甲/弓、人造暗物质系列、改良型不死图腾、不稳定湮灭弹）。
 * 旧线迁移时只登记了已迁移物品的子集，导致许多物品缺少描述；本表补齐为完整清单。</p>
 *
 * <p>普通物品 / 方块 / 盔甲 / 核心由本类 {@link ItemTooltipEvent}（LOWEST 优先级）统一插入到索引 1（名称之后、属性/提示之前），
 * 多行描述（语言值内 {@code \n}）逐行展开；{@link #addDescription} 仍保留给需要在模式提示上方手动插描述的工具调用。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ItemDescriptions {
    private ItemDescriptions() {
    }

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
        // 功能方块 / 终端 / 人造黑洞存储系列
        put(map, ModItems.PRIDE_TERMINAL.get(), "pride_terminal");
        put(map, ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get(), "pride_crafting_table");
        put(map, ModBlocks.PRIDE_COMPRESSOR_ITEM.get(), "pride_matter_compressor");
        put(map, ModBlocks.DARK_MATTER_LAB_ITEM.get(), "dark_matter_lab");
        put(map, ModBlocks.ORIGIN_ANALYST_ITEM.get(), "pride_origin_analyst");
        put(map, ModBlocks.NETHER_PRESSURE_CORE_ITEM.get(), "nether_pressure_core");
        put(map, ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), "artificial_blackhole_drive");
        put(map, DriveArrayRegistrations.ITEM.get(), "artificial_blackhole_drive_array");
        put(map, ReaderRegistrations.ITEM.get(), "artificial_blackhole_reader");
        put(map, ReaderRegistrations.MOBILE_READER.get(), "artificial_blackhole_mobile_reader");
        put(map, InterfaceRegistrations.ITEM.get(), "artificial_blackhole_interface");

        // 材料
        put(map, ModItems.SUPERBIA_INGOT.get(), "superbia_ingot");
        put(map, ModItems.UNSTABLE_SUPERBIA_INGOT.get(), "unstable_superbia_ingot");
        put(map, ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get(), "artificial_bedrock");
        put(map, ModItems.TINY_BLACKHOLE.get(), "tiny_artificial_blackhole");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER.get(), "artificial_dark_matter");
        put(map, ModItems.GALAXY_IN_JAR.get(), "galaxy_in_jar");
        put(map, ModItems.SUPERBIA_NUGGET.get(), "superbia_nugget");
        put(map, ModBlocks.SUPERBIA_BLOCK_ITEM.get(), "superbia_block");

        // 九种核心
        put(map, ModItems.PRIDE_COPPER_CORE.get(), "pride_copper_core");
        put(map, ModItems.PRIDE_IRON_CORE.get(), "pride_iron_core");
        put(map, ModItems.PRIDE_GOLD_CORE.get(), "pride_gold_core");
        put(map, ModItems.PRIDE_DIAMOND_CORE.get(), "pride_diamond_core");
        put(map, ModItems.PRIDE_EMERALD_CORE.get(), "pride_emerald_core");
        put(map, ModItems.PRIDE_NETHERITE_CORE.get(), "pride_netherite_core");
        put(map, ModItems.PRIDE_COAL_CORE.get(), "pride_coal_core");
        put(map, ModItems.PRIDE_REDSTONE_CORE.get(), "pride_redstone_core");
        put(map, ModItems.PRIDE_LAPIS_CORE.get(), "pride_lapis_core");
        put(map, ModItems.PRIDE_ORIGIN_CORE.get(), "pride_origin_core");

        // 傲慢武器 / 工具
        put(map, ModItems.SUPERBIA_SWORD.get(), "superbia_sword");
        put(map, ModItems.SUPERBIA_SPEAR.get(), "superbia_spear");
        put(map, ModItems.SUPERBIA_PICKAXE.get(), "superbia_pickaxe");
        put(map, ModItems.SUPERBIA_AXE.get(), "superbia_axe");
        put(map, ModItems.SUPERBIA_SHOVEL.get(), "superbia_shovel");
        put(map, ModItems.SUPERBIA_HOE.get(), "superbia_hoe");
        put(map, ModItems.SUPERBIA_BOW.get(), "superbia_bow");

        // 傲慢盔甲
        put(map, ModItems.SUPERBIA_HELMET.get(), "superbia_helmet");
        put(map, ModItems.SUPERBIA_CHESTPLATE.get(), "superbia_chestplate");
        put(map, ModItems.SUPERBIA_LEGGINGS.get(), "superbia_leggings");
        put(map, ModItems.SUPERBIA_BOOTS.get(), "superbia_boots");
        put(map, ModItems.SUPERBIA_HORSE_ARMOR.get(), "superbia_horse_armor");
        put(map, ModItems.SUPERBIA_WOLF_ARMOR.get(), "superbia_wolf_armor");
        put(map, ModItems.SUPERBIA_NAUTILUS_ARMOR.get(), "superbia_nautilus_armor");
        put(map, ModItems.SUPERBIA_HARNESS.get(), "superbia_harness");

        // 人造基岩武器 / 工具 / 弓 / 盔甲
        put(map, ModItems.ARTIFICIAL_BEDROCK_SWORD.get(), "artificial_bedrock_sword");
        put(map, ModItems.ARTIFICIAL_BEDROCK_PICKAXE.get(), "artificial_bedrock_pickaxe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_AXE.get(), "artificial_bedrock_axe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_SHOVEL.get(), "artificial_bedrock_shovel");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HOE.get(), "artificial_bedrock_hoe");
        put(map, ModItems.ARTIFICIAL_BEDROCK_BOW.get(), "artificial_bedrock_bow");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HELMET.get(), "artificial_bedrock_helmet");
        put(map, ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE.get(), "artificial_bedrock_chestplate");
        put(map, ModItems.ARTIFICIAL_BEDROCK_LEGGINGS.get(), "artificial_bedrock_leggings");
        put(map, ModItems.ARTIFICIAL_BEDROCK_BOOTS.get(), "artificial_bedrock_boots");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HORSE_ARMOR.get(), "artificial_bedrock_horse_armor");
        put(map, ModItems.ARTIFICIAL_BEDROCK_WOLF_ARMOR.get(), "artificial_bedrock_wolf_armor");
        put(map, ModItems.ARTIFICIAL_BEDROCK_SPEAR.get(), "artificial_bedrock_spear");
        put(map, ModItems.ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR.get(), "artificial_bedrock_nautilus_armor");
        put(map, ModItems.ARTIFICIAL_BEDROCK_HARNESS.get(), "artificial_bedrock_harness");

        // 人造暗物质系列 / 改良型不死图腾 / 不稳定湮灭弹
        put(map, ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get(), "artificial_dark_matter_shield");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get(), "artificial_dark_matter_trident");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER_CROSSBOW.get(), "artificial_dark_matter_crossbow");
        put(map, ModItems.ARTIFICIAL_DARK_MATTER_MACE.get(), "artificial_dark_matter_mace");
        put(map, ModItems.ADVANCED_UNDYING_TOTEM.get(), "advanced_undying_totem");
        put(map, ModItems.UNSTABLE_SUPERBIA_BOMB.get(), "unstable_superbia_bomb");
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
