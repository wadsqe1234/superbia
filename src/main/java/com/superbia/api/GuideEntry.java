package com.superbia.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * 图鉴条目。
 *
 * <pre>
 * {
 *   "id": "pride_terminal",
 *   "category": "intro",
 * *   "icon": "superbia:pride_terminal",
 *   "items": ["superbia:pride_terminal"],
 *   "recipes": ["superbia:pride_terminal"]
 * }
 * </pre>
 *
 * <p>标题与正文使用语言键 {@code guide.superbia.<id>.title} / {@code .text}，
 * 正文支持 {@code {{item:superbia:xxx}}} 内联图标。</p>
 */
public record GuideEntry(
        String id,
        GuideCategory category,
        int order,
        Identifier icon,
        List<Identifier> items,
        List<Identifier> recipes,
        List<List<String>> structure,
        List<String> aliases,
        String machine
) {
    public static final Codec<GuideEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(GuideEntry::id),
            GuideCategory.CODEC.optionalFieldOf("category", GuideCategory.INTRO).forGetter(GuideEntry::category),
            Codec.INT.optionalFieldOf("order", 0).forGetter(GuideEntry::order),
            Identifier.CODEC.fieldOf("icon").forGetter(GuideEntry::icon),
            Identifier.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(GuideEntry::items),
            Identifier.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(GuideEntry::recipes),
            Codec.STRING.listOf().listOf().optionalFieldOf("structure", List.of())
                    .forGetter(GuideEntry::structure),
            Codec.STRING.listOf().optionalFieldOf("aliases", List.of())
                    .forGetter(GuideEntry::aliases),
            Codec.STRING.optionalFieldOf("machine", "").forGetter(GuideEntry::machine)
    ).apply(instance, GuideEntry::new));

    public static final Codec<List<GuideEntry>> LIST_CODEC = CODEC.listOf();
}
