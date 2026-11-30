package com.superbia.client;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.superbia.Superbia;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.slf4j.Logger;

import java.io.IOException;

/**
 * 视差星空着色器（程序化、无纹理采样）。
 *
 * uniforms：time（秒）、yaw/pitch（相机朝向，视差来源）、tint、density。
 */
public final class SuperbiaShaders {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static ShaderInstance COSMIC;
    public static Uniform TIME;
    public static Uniform YAW;
    public static Uniform PITCH;
    public static Uniform TINT;
    public static Uniform DENSITY;

    private SuperbiaShaders() {}

    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "cosmic"),
                            DefaultVertexFormat.BLOCK),
                    shader -> {
                        COSMIC = shader;
                        TIME = shader.getUniform("time");
                        YAW = shader.getUniform("yaw");
                        PITCH = shader.getUniform("pitch");
                        TINT = shader.getUniform("tint");
                        DENSITY = shader.getUniform("density");
                        if (TINT != null) {
                            TINT.set(0.62F, 0.72F, 1.0F);
                        }
                        if (DENSITY != null) {
                            DENSITY.set(0.4F);
                        }
                        LOGGER.info("[superbia] parallax cosmic shader loaded (time={}, yaw={}, pitch={})",
                                TIME != null, YAW != null, PITCH != null);
                    });
        } catch (IOException e) {
            LOGGER.error("[superbia] failed to load parallax cosmic shader", e);
        }
    }

    /** 每帧在绘制前调用：推进时间并按相机朝向更新视差参数。 */
    public static void prepare(Camera camera) {
        if (TIME != null) {
            TIME.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
        }
        if (camera != null) {
            if (YAW != null) {
                YAW.set(camera.getYRot());
            }
            if (PITCH != null) {
                PITCH.set(camera.getXRot());
            }
        }
    }
}
