package com.superbia.research;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * 一个研发节点。
 *
 * <pre>
 * {
 *   "tier": "ultimate",
 *   "hidden": true,
 *   "icon": "superbia:superbia_sword",
 *   "x": 4, "y": 2,
 *   "requires": ["superbia:other_id"],
 *   "stages": [
 *     { "objectives": [ ... ] },
 *     { "objectives": [ ... ] }
 *   ],
 *   "unlocks": ["superbia_gear"]
 * }
 * </pre>
 *
 * <p>必须**手动开始**（界面里的"开始研发"按钮）之后才会累计进度；
 * 所有阶段完成后才算彻底解锁。</p>
 */
public record ResearchDefinition(
        ResearchTier tier,
        boolean hidden,
        boolean obfuscatedDesc,
        ResourceLocation icon,
        int x,
        int y,
        List<ResourceLocation> requires,
        List<ResearchStage> stages,
        List<String> unlocks
) {
    public static final Codec<ResearchDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResearchTier.CODEC.optionalFieldOf("tier", ResearchTier.BASIC).forGetter(ResearchDefinition::tier),
            Codec.BOOL.optionalFieldOf("hidden", false).forGetter(ResearchDefinition::hidden),
            Codec.BOOL.optionalFieldOf("obfuscated_desc", false)
                    .forGetter(ResearchDefinition::obfuscatedDesc),
            ResourceLocation.CODEC.fieldOf("icon").forGetter(ResearchDefinition::icon),
            Codec.INT.optionalFieldOf("x", 0).forGetter(ResearchDefinition::x),
            Codec.INT.optionalFieldOf("y", 0).forGetter(ResearchDefinition::y),
            ResourceLocation.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(ResearchDefinition::requires),
            ResearchStage.CODEC.listOf().fieldOf("stages").forGetter(ResearchDefinition::stages),
            Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(ResearchDefinition::unlocks)
    ).apply(instance, ResearchDefinition::new));

    /** 阶段数量（至少 1）。 */
    public int stageCount() {
        return Math.max(1, stages.size());
    }

    /** 某个阶段的起始下标（把各阶段目标拍平后的偏移）。 */
    public int stageOffset(int stage) {
        int offset = 0;
        for (int i = 0; i < Math.min(stage, stages.size()); i++) {
            offset += stages.get(i).objectives().size();
        }
        return offset;
    }

    /** 所有目标的总数（用于进度数组长度）。 */
    public int totalObjectives() {
        return Math.max(1, stageOffset(stages.size()));
    }

    /** 某个阶段的目标列表（越界时返回空）。 */
    public List<ResearchObjective> objectivesOfStage(int stage) {
        if (stage < 0 || stage >= stages.size()) {
            return List.of();
        }
        return stages.get(stage).objectives();
    }
}
