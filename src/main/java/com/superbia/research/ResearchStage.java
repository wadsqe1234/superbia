package com.superbia.research;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * 研发阶段：一个阶段包含若干目标，全部达成后进入下一阶段。
 *
 * <pre>
 * "stages": [
 *   { "objectives": [ ... ] },
 *   { "objectives": [ ... ] }
 * ]
 * </pre>
 */
public record ResearchStage(List<ResearchObjective> objectives) {
    public static final Codec<ResearchStage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResearchObjective.CODEC.listOf().fieldOf("objectives").forGetter(ResearchStage::objectives)
    ).apply(instance, ResearchStage::new));
}
