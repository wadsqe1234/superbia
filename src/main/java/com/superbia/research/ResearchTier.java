package com.superbia.research;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 研发等级 —— 也是界面的分页依据。 */
public enum ResearchTier implements StringRepresentable {
    BASIC("basic"),          // 初级研发
    ADVANCED("advanced"),    // 进阶研发
    EXPERT("expert"),        // 高级研发
    ULTIMATE("ultimate");    // 终极研发

    public static final Codec<ResearchTier> CODEC = StringRepresentable.fromEnum(ResearchTier::values);

    private final String name;

    ResearchTier(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
