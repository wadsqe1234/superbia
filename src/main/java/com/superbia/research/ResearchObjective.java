package com.superbia.research;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Optional;

/**
 * 一条研发目标。
 *
 * <p>用一个通用结构覆盖多种条件（击杀 / 观察 / 行走 / 耐久 / 收集 / 合成 / 放置 / 破坏 /
 * 使用 / 持有 / 维度 / 群系 / 高度），避免为每种条件写一个类。</p>
 *
 * <pre>
 * { "type": "kill",  "target": "minecraft:zombie", "count": 20 }
 * { "type": "observe", "target": "minecraft:enderman", "count": 3, "seconds": 2.5 }
 * { "type": "walk_equipped", "items": ["superbia:superbia_boots"], "count": 200,
 *   "require_all": false, "movement": "sprint" }
 * { "type": "deplete_durability", "target": "minecraft:diamond_pickaxe", "count": 500 }
 * { "type": "have_item", "target": "superbia:superbia_ingot", "count": 1 }
 * { "type": "height", "min": 200, "max": 320, "count": 1 }
 * </pre>
 */
public record ResearchObjective(
        Kind kind,
        Optional<ResourceLocation> target,
        Optional<ResourceLocation> tag,
        Optional<ResourceLocation> target2,
        String label,
        int count,
        int min,
        int max,
        List<ResourceLocation> items,
        boolean requireAll,
        double seconds,
        Movement movement
) {
    public static final Codec<ResearchObjective> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Kind.CODEC.fieldOf("type").forGetter(ResearchObjective::kind),
            ResourceLocation.CODEC.optionalFieldOf("target").forGetter(ResearchObjective::target),
            ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(ResearchObjective::tag),
            ResourceLocation.CODEC.optionalFieldOf("target2").forGetter(ResearchObjective::target2),
            Codec.STRING.optionalFieldOf("label", "").forGetter(ResearchObjective::label),
            Codec.INT.optionalFieldOf("count", 1).forGetter(ResearchObjective::count),
            Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(ResearchObjective::min),
            Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(ResearchObjective::max),
            ResourceLocation.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(ResearchObjective::items),
            Codec.BOOL.optionalFieldOf("require_all", false).forGetter(ResearchObjective::requireAll),
            Codec.DOUBLE.optionalFieldOf("seconds", 1.0).forGetter(ResearchObjective::seconds),
            Movement.CODEC.optionalFieldOf("movement", Movement.ANY).forGetter(ResearchObjective::movement)
    ).apply(instance, ResearchObjective::new));

    /** 判断某个物品是否匹配本目标（支持物品标签）。 */
    public boolean matchesItem(net.minecraft.world.item.ItemStack stack) {
        if (tag.isPresent()) {
            return stack.is(net.minecraft.tags.TagKey.create(
                    net.minecraft.core.registries.Registries.ITEM, tag.get()));
        }
        return target.map(id -> net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem()).equals(id)).orElse(false);
    }

    /** 目标计数（维度/群系/高度只需 1 次）。 */
    public int targetCount() {
        return switch (kind) {
            case DIMENSION, BIOME, HEIGHT, HAVE_ITEM, HAVE_ALL -> 1;
            default -> Math.max(1, count);
        };
    }

    /** 行走目标统计的运动方式。 */
    public enum Movement implements StringRepresentable {
        ANY("any"), WALK("walk"), SPRINT("sprint"), FLY("fly"), SWIM("swim");

        public static final Codec<Movement> CODEC = StringRepresentable.fromEnum(Movement::values);

        private final String name;

        Movement(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public enum Kind implements StringRepresentable {
        KILL("kill"),
        OBSERVE("observe"),
        OBSERVE_BLOCK("observe_block"),
        BREAK_ITEM("break_item"),
        WALK_EQUIPPED("walk_equipped"),
        DEPLETE_DURABILITY("deplete_durability"),
        COLLECT("collect"),
        CRAFT("craft"),
        PLACE_BLOCK("place_block"),
        BREAK_BLOCK("break_block"),
        USE_ITEM("use_item"),
        HAVE_ITEM("have_item"),
        HAVE_ALL("have_all"),
        DIMENSION("dimension"),
        BIOME("biome"),
        HEIGHT("height");

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
