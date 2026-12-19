package com.superbia.guide;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 指导书的目录分类（原 ResearchTier 分页；研发系统移除后改为目录，条目按目录归类）。 */
public enum GuideCategory implements StringRepresentable {
    INTRO("intro"),            // 介绍
    MACHINES("machines"),      // 合成设备
    MATERIALS("materials"),    // 材料
    UTILITY("utility"),        // 实用物品
    EQUIPMENT("equipment");    // 装备

    public static final Codec<GuideCategory> CODEC = StringRepresentable.fromEnum(GuideCategory::values);

    private final String name;

    GuideCategory(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
