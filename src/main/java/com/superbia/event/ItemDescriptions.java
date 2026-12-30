package com.superbia.event;

import com.superbia.ModBlocks;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.item.ArtificialBedrockArmorItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 物品**描述**（tooltip 里那行灰色斜体文字）。
 *
 * <h2>两种接入方式</h2>
 * <ul>
 *   <li><b>普通物品 / 方块 / 盔甲 / 核心</b>：由本类的 {@link ItemTooltipEvent} 处理器统一追加到末尾；</li>
 *   <li><b>工具（镐/斧/铲/锄/弓）</b>：它们的 tooltip 里还有"模式：开/关"等行，
 *       描述必须排在那些行**上面**，所以由各自的 {@code appendHoverText} 调用
 *       {@link #addDescription(ItemStack, List)} 手动插入（本类会跳过它们，避免重复）。</li>
 * </ul>
 *
 * <p>语言键统一为 {@code item.superbia.<id>.desc}。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ItemDescriptions {
    private ItemDescriptions() {}

    /** 惰性构建：类可能在注册完成前就被加载，不能在这里直接取 DeferredHolder。 */
    private static Map<Item, String> KEYS;

    private static void put(Item item, String id) {
        if (item != null) {
            KEYS.put(item, "item.superbia." + id + ".desc");
        }
    }

    private static Item byId(String id) {
        var key = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Superbia.MODID, id);
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(key);
    }

    private static Map<Item, String> keys() {
        if (KEYS == null) {
            KEYS = new HashMap<>();
            build();
        }
        return KEYS;
    }

    private static void build() {
        // 功能方块
        put(ModItems.PRIDE_TERMINAL.get(), "pride_terminal");
        put(ModBlocks.PRIDE_CRAFTING_TABLE_ITEM.get(), "pride_crafting_table");

        put(ModBlocks.PRIDE_COMPRESSOR_ITEM.get(), "pride_matter_compressor");
        put(ModBlocks.DARK_MATTER_LAB_ITEM.get(), "dark_matter_lab");
        put(ModBlocks.ORIGIN_ANALYST_ITEM.get(), "pride_origin_analyst");
        put(ModBlocks.NETHER_PRESSURE_CORE_ITEM.get(), "nether_pressure_core");
        put(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), "artificial_blackhole_drive");
        put(ModBlocks.ARTIFICIAL_BLACKHOLE_DRIVE_ARRAY_ITEM.get(), "artificial_blackhole_drive_array");
        put(ModBlocks.ARTIFICIAL_BLACKHOLE_READER_ITEM.get(), "artificial_blackhole_reader");
        put(ModItems.ARTIFICIAL_BLACKHOLE_MOBILE_READER.get(), "artificial_blackhole_mobile_reader");
        put(ModBlocks.ARTIFICIAL_BLACKHOLE_INTERFACE_ITEM.get(), "artificial_blackhole_interface");

        // 材料
        put(ModItems.SUPERBIA_INGOT.get(), "superbia_ingot");
        put(ModItems.UNSTABLE_SUPERBIA_INGOT.get(), "unstable_superbia_ingot");
        put(ModBlocks.ARTIFICIAL_BEDROCK_ITEM.get(), "artificial_bedrock");
        put(ModItems.TINY_BLACKHOLE.get(), "tiny_artificial_blackhole");
        put(ModItems.ARTIFICIAL_DARK_MATTER.get(), "artificial_dark_matter");
        put(ModItems.GALAXY_IN_JAR.get(), "galaxy_in_jar");
        put(ModItems.SUPERBIA_NUGGET.get(), "superbia_nugget");
        put(ModBlocks.SUPERBIA_BLOCK_ITEM.get(), "superbia_block");
        for (String id : new String[]{
                "artificial_bedrock_sword", "artificial_bedrock_pickaxe", "artificial_bedrock_axe",
                "artificial_bedrock_shovel", "artificial_bedrock_hoe", "artificial_bedrock_bow",
                "artificial_bedrock_helmet", "artificial_bedrock_chestplate",
                "artificial_bedrock_leggings", "artificial_bedrock_boots",
                "artificial_bedrock_horse_armor", "artificial_bedrock_wolf_armor"}) {
            put(byId(id), id);
        }

        // 九种核心
        put(ModItems.PRIDE_COPPER_CORE.get(), "pride_copper_core");
        put(ModItems.PRIDE_IRON_CORE.get(), "pride_iron_core");
        put(ModItems.PRIDE_GOLD_CORE.get(), "pride_gold_core");
        put(ModItems.PRIDE_DIAMOND_CORE.get(), "pride_diamond_core");
        put(ModItems.PRIDE_EMERALD_CORE.get(), "pride_emerald_core");
        put(ModItems.PRIDE_NETHERITE_CORE.get(), "pride_netherite_core");
        put(ModItems.PRIDE_COAL_CORE.get(), "pride_coal_core");
        put(ModItems.PRIDE_REDSTONE_CORE.get(), "pride_redstone_core");
        put(ModItems.PRIDE_LAPIS_CORE.get(), "pride_lapis_core");
        put(ModItems.PRIDE_ORIGIN_CORE.get(), "pride_origin_core");

        // 武器与工具（工具由自身 appendHoverText 插入，排在模式提示上方）
        put(ModItems.SUPERBIA_SWORD.get(), "superbia_sword");
        put(ModItems.SUPERBIA_PICKAXE.get(), "superbia_pickaxe");
        put(ModItems.SUPERBIA_AXE.get(), "superbia_axe");
        put(ModItems.SUPERBIA_SHOVEL.get(), "superbia_shovel");
        put(ModItems.SUPERBIA_HOE.get(), "superbia_hoe");
        put(ModItems.SUPERBIA_BOW.get(), "superbia_bow");

        // 人造暗物质系列与改良型不死图腾
        put(ModItems.ARTIFICIAL_DARK_MATTER_SHIELD.get(), "artificial_dark_matter_shield");
        put(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get(), "artificial_dark_matter_trident");
        put(ModItems.ARTIFICIAL_DARK_MATTER_CROSSBOW.get(), "artificial_dark_matter_crossbow");
        put(ModItems.ARTIFICIAL_DARK_MATTER_MACE.get(), "artificial_dark_matter_mace");
        put(ModItems.ADVANCED_UNDYING_TOTEM.get(), "advanced_undying_totem");
        put(ModItems.UNSTABLE_SUPERBIA_BOMB.get(), "unstable_superbia_bomb");

        // 盔甲
        put(ModItems.SUPERBIA_HELMET.get(), "superbia_helmet");
        put(ModItems.SUPERBIA_CHESTPLATE.get(), "superbia_chestplate");
        put(ModItems.SUPERBIA_LEGGINGS.get(), "superbia_leggings");
        put(ModItems.SUPERBIA_BOOTS.get(), "superbia_boots");
        put(ModItems.SUPERBIA_HORSE_ARMOR.get(), "superbia_horse_armor");
        put(ModItems.SUPERBIA_WOLF_ARMOR.get(), "superbia_wolf_armor");

    }

    /** 该物品是否有描述。 */
    public static boolean hasDescription(ItemStack stack) {
        return !stack.isEmpty() && keys().containsKey(stack.getItem());
    }

    /** 手动追加描述（供工具在自己的 tooltip 里、模式提示之前调用）。 */
    public static void addDescription(ItemStack stack, List<Component> tooltip) {
        String key = stack.isEmpty() ? null : keys().get(stack.getItem());
        if (key == null) {
            return;
        }
        tooltip.addAll(describedLines(key));
    }

    /** Resolves the localized description and turns each embedded newline into its own tooltip line. */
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

    /** 其余物品：统一追加到 tooltip 末尾。 */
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
        java.util.List<Component> lines = event.getToolTip();
        List<Component> described = describedLines(key);
        // 永远紧跟名称：插在索引 1（名称之后、所有属性/提示/注册名之前），多行按顺序展开。
        int insert = lines.isEmpty() ? 0 : 1;
        lines.addAll(insert, described);
        if (ArtificialBedrockArmorItem.hasElytra(stack)) {
            lines.add(insert + described.size(), Component.translatable(
                    "tooltip.superbia.artificial_bedrock_chestplate.elytra").withStyle(ChatFormatting.GOLD));
        }
    }
}
