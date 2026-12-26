package com.superbia.api;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** 指导书目录分类；枚举顺序即终端目录页的显示顺序。 */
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
