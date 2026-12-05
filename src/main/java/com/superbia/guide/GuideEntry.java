package com.superbia.guide;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.superbia.research.ResearchTier;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * 图鉴条目。
 *
 * <pre>
 * {
 *   "id": "pride_terminal",
 *   "tier": "basic",
 *   "unlock": "",                                  // 空 = 始终可见
 *   "icon": "superbia:pride_terminal",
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
        ResearchTier tier,
        String unlock,
        ResourceLocation icon,
        List<ResourceLocation> items,
        List<ResourceLocation> recipes,
        List<List<String>> structure,
        List<String> aliases,
        String machine
) {
    public static final Codec<GuideEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(GuideEntry::id),
            ResearchTier.CODEC.optionalFieldOf("tier", ResearchTier.BASIC).forGetter(GuideEntry::tier),
            Codec.STRING.optionalFieldOf("unlock", "").forGetter(GuideEntry::unlock),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(GuideEntry::icon),
            ResourceLocation.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(GuideEntry::items),
            ResourceLocation.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(GuideEntry::recipes),
            Codec.STRING.listOf().listOf().optionalFieldOf("structure", List.of())
                    .forGetter(GuideEntry::structure),
            Codec.STRING.listOf().optionalFieldOf("aliases", List.of())
                    .forGetter(GuideEntry::aliases),
            Codec.STRING.optionalFieldOf("machine", "").forGetter(GuideEntry::machine)
    ).apply(instance, GuideEntry::new));

    public static final Codec<List<GuideEntry>> LIST_CODEC = CODEC.listOf();
}
