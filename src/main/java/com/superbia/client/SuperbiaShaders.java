package com.superbia.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.superbia.Superbia;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.slf4j.Logger;

import java.io.IOException;

/**
 * 物品星空覆层用的着色器。
 *
 * <p>{@code COSMIC_SHELL} 是「16 层球面采样」星空：用图集里同时取到星芒母题与遮罩，
 * 因此**只采样一张纹理**（{@code Sampler0}），不存在多张纹理的绑定问题。</p>
 */
public final class SuperbiaShaders {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** 球面采样星空（图集单采样：母题 + 遮罩）。 */
    public static ShaderInstance COSMIC_SHELL;

    /** 盔甲覆层（玩家模型上的星空/诊断效果）。 */
    public static ShaderInstance COSMIC_ARMOR;

    /** 背翼底面/亮边（带像素溶解）。 */
    public static ShaderInstance WING;

    /** 湮灭弹新特效：贴图公告板 + fbm 侵蚀/等离子丝（烟雾与辉光共用，glow uniform 区分）。 */
    public static ShaderInstance NUKE;

    private SuperbiaShaders() {}

    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "cosmic_shell"),
                            DefaultVertexFormat.NEW_ENTITY),
                    shader -> {
                        COSMIC_SHELL = shader;
                    });
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "cosmic_armor"),
                            DefaultVertexFormat.NEW_ENTITY),
                    shader -> {
                        COSMIC_ARMOR = shader;
                    });
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "wing"),
                            DefaultVertexFormat.NEW_ENTITY),
                    shader -> {
                        WING = shader;
                    });
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "nuke_fx"),
                            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP),
                    shader -> {
                        NUKE = shader;
                    });
        } catch (IOException e) {
            LOGGER.error("[superbia] failed to load cosmic shell shader", e);
        }
    }
}
