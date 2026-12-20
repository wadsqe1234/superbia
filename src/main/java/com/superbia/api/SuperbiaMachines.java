package com.superbia.api;

import com.superbia.SuperbiaConfig;
import com.superbia.block.OriginAnalystBlockEntity;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/** 机器规则的只读访问：本源解析配方表与两项每份产出所需材料数。 */
public final class SuperbiaMachines {
    private SuperbiaMachines() {}

    /** 本源解析的一条转换：材料 → 核心。 */
    public record Conversion(Item material, Item core) {}

    /** 本源解析器全部转换的不可变快照，按内部表顺序。 */
    public static List<Conversion> originAnalystConversions() {
        Item[][] table = OriginAnalystBlockEntity.CONVERSIONS;
        List<Conversion> result = new ArrayList<>(table.length);
        for (Item[] pair : table) {
            result.add(new Conversion(pair[0], pair[1]));
        }
        return List.copyOf(result);
    }

    /** 物质凝聚器每产出一个微型人造黑洞需要的物品数（当前配置值）。 */
    public static int compressorItemsPerOutput() {
        return SuperbiaConfig.compressorItemsPerOutput();
    }

    /** 本源解析器每产出一个核心需要的材料数（当前配置值）。 */
    public static int originAnalystItemsPerCore() {
        return SuperbiaConfig.originAnalystItemsPerCore();
    }
}
