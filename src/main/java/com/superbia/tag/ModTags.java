package com.superbia.tag;

import com.superbia.Superbia;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.Item;

/**
 * 本模组的物品标签。
 *
 * <p>{@code superbia:immortal}：掉落物形态"不朽"——不会消失、不会被烧毁、
 * 不会被仙人掌或爆炸摧毁；但仍然可以被指令清除、也会掉进虚空后消失。
 * 标签是数据驱动的，数据包可以自由增删条目。</p>
 */
public final class ModTags {
    private ModTags() {}

    /** 掉落物不朽：不会消失、不可摧毁。 */
    public static final TagKey<Item> IMMORTAL = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "immortal"));

    /** 掉落物坚固：不可摧毁，但会随时间正常消失。 */
    public static final TagKey<Item> HARDEN = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "harden"));

    /** 物质凝聚器黑名单：标签内的物品不能投入增加进度。 */
    public static final TagKey<Item> COMPRESSOR_BLACKLIST = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "compressor_blacklist"));

    /** 防缴械：掉落物不会在受保护玩家附近生成。 */
    public static final TagKey<Item> ANTI_DISARM = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "anti_disarm"));

    /** Blocks carrying this tag are skipped by the unstable annihilation bomb's clearing pass. */
    public static final TagKey<Block> ANNIHILATION_BOMB_IMMUNITY = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "annihilation_bomb_immunity"));
}
