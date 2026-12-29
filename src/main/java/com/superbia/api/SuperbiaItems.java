package com.superbia.api;

import com.superbia.ModItems;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

/**
 * 工具与装备物品的只读身份访问器。
 * 仅供运行期取得物品实例做身份判断，不暴露注册表、属性或行为修改入口。
 */
public final class SuperbiaItems {
    private SuperbiaItems() {}

    // ── 傲慢系列 ────────────────────────────────────────────────────────────
    public static final Supplier<Item> SUPERBIA_SWORD = ModItems.SUPERBIA_SWORD::get;
    public static final Supplier<Item> SUPERBIA_BOW = ModItems.SUPERBIA_BOW::get;
    public static final Supplier<Item> SUPERBIA_PICKAXE = ModItems.SUPERBIA_PICKAXE::get;
    public static final Supplier<Item> SUPERBIA_AXE = ModItems.SUPERBIA_AXE::get;
    public static final Supplier<Item> SUPERBIA_SHOVEL = ModItems.SUPERBIA_SHOVEL::get;
    public static final Supplier<Item> SUPERBIA_HOE = ModItems.SUPERBIA_HOE::get;
    public static final Supplier<Item> SUPERBIA_HELMET = ModItems.SUPERBIA_HELMET::get;
    public static final Supplier<Item> SUPERBIA_CHESTPLATE = ModItems.SUPERBIA_CHESTPLATE::get;
    public static final Supplier<Item> SUPERBIA_LEGGINGS = ModItems.SUPERBIA_LEGGINGS::get;
    public static final Supplier<Item> SUPERBIA_BOOTS = ModItems.SUPERBIA_BOOTS::get;
    public static final Supplier<Item> SUPERBIA_HORSE_ARMOR = ModItems.SUPERBIA_HORSE_ARMOR::get;
    public static final Supplier<Item> SUPERBIA_WOLF_ARMOR = ModItems.SUPERBIA_WOLF_ARMOR::get;
    public static final Supplier<Item> SUPERBIA_SPEAR = ModItems.SUPERBIA_SPEAR::get;
    public static final Supplier<Item> SUPERBIA_NAUTILUS_ARMOR = ModItems.SUPERBIA_NAUTILUS_ARMOR::get;
    public static final Supplier<Item> SUPERBIA_HARNESS = ModItems.SUPERBIA_HARNESS::get;

    // ── 人造基岩系列 ────────────────────────────────────────────────────────
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_SWORD = ModItems.ARTIFICIAL_BEDROCK_SWORD::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_PICKAXE = ModItems.ARTIFICIAL_BEDROCK_PICKAXE::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_AXE = ModItems.ARTIFICIAL_BEDROCK_AXE::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_SHOVEL = ModItems.ARTIFICIAL_BEDROCK_SHOVEL::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_HOE = ModItems.ARTIFICIAL_BEDROCK_HOE::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_BOW = ModItems.ARTIFICIAL_BEDROCK_BOW::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_HELMET = ModItems.ARTIFICIAL_BEDROCK_HELMET::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_CHESTPLATE = ModItems.ARTIFICIAL_BEDROCK_CHESTPLATE::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_LEGGINGS = ModItems.ARTIFICIAL_BEDROCK_LEGGINGS::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_BOOTS = ModItems.ARTIFICIAL_BEDROCK_BOOTS::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_HORSE_ARMOR = ModItems.ARTIFICIAL_BEDROCK_HORSE_ARMOR::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_WOLF_ARMOR = ModItems.ARTIFICIAL_BEDROCK_WOLF_ARMOR::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_SPEAR = ModItems.ARTIFICIAL_BEDROCK_SPEAR::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR = ModItems.ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR::get;
    public static final Supplier<Item> ARTIFICIAL_BEDROCK_HARNESS = ModItems.ARTIFICIAL_BEDROCK_HARNESS::get;

    // ── 人造暗物质系列 ──────────────────────────────────────────────────────
    public static final Supplier<Item> ARTIFICIAL_DARK_MATTER_SHIELD = ModItems.ARTIFICIAL_DARK_MATTER_SHIELD::get;
    public static final Supplier<Item> ARTIFICIAL_DARK_MATTER_TRIDENT = ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT::get;
    public static final Supplier<Item> ARTIFICIAL_DARK_MATTER_CROSSBOW = ModItems.ARTIFICIAL_DARK_MATTER_CROSSBOW::get;
    public static final Supplier<Item> ARTIFICIAL_DARK_MATTER_MACE = ModItems.ARTIFICIAL_DARK_MATTER_MACE::get;

    // ── 实用物品 ────────────────────────────────────────────────────────────
    public static final Supplier<Item> ADVANCED_UNDYING_TOTEM = ModItems.ADVANCED_UNDYING_TOTEM::get;
    public static final Supplier<Item> UNSTABLE_SUPERBIA_BOMB = ModItems.UNSTABLE_SUPERBIA_BOMB::get;
    /** 人造黑洞驱动器：存储盘身份访问器（不暴露存储内容或行为；阵列方块不在 API 范围）。 */
    public static final Supplier<Item> ARTIFICIAL_BLACKHOLE_DRIVE = ModItems.ARTIFICIAL_BLACKHOLE_DRIVE::get;
}
