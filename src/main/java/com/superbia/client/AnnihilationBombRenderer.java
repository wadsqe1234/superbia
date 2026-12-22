package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.superbia.entity.FallingAnnihilationBomb;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 下落湮灭弹的程序化 3D 模型：紫黑色 Fat Man 式核弹（四片后掠尾翼、收束尾段、
 * 宽弹腹、黄色警示带、紫色星辰能量弹头）。使用 POSITION_COLOR 纯色几何体绘制，
 * 不依赖贴图或模型 JSON。
 */
public class AnnihilationBombRenderer extends EntityRenderer<FallingAnnihilationBomb> {
    /** 3D 实体整体放大倍率（图标保持 16×16，仅实体模型放大）。 */
    private static final float MODEL_SCALE = 1.95F;
    // 星海终端重制配色：黑曜紫弹体 + 冷钢蓝尾翼 + 琥珀金危险带 + 品紫星核（与手持图标同一套色）
    private static final int BODY = 0x2B3560;
    private static final int BODY_DARK = 0x131829;
    private static final int BODY_LIGHT = 0x5F78B0;
    private static final int FIN = 0x3C4A7E;
    private static final int HAZARD = 0xF4AA3A;
    private static final int HAZARD_DARK = 0xC77020;
    private static final int ENERGY = 0x8A3FE0;
    private static final int ENERGY_BRIGHT = 0xE2A6FF;

    public AnnihilationBombRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.8F;
    }

    @Override
    public ResourceLocation getTextureLocation(FallingAnnihilationBomb entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(FallingAnnihilationBomb entity, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        pose.pushPose();
        pose.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        pose.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * 2.0F));

        VertexConsumer solid = buffers.getBuffer(SuperbiaRenderTypes.BLACKHOLE_CORE);

        // 尾端收束段与尾部尖头
        box(pose, solid, -0.30F, 2.32F, -0.30F, 0.30F, 2.58F, 0.30F, BODY_DARK);
        box(pose, solid, -0.50F, 1.98F, -0.50F, 0.50F, 2.34F, 0.50F, BODY_LIGHT);
        // 上半收束、弹腹、下半收束
        box(pose, solid, -0.74F, 1.64F, -0.74F, 0.74F, 2.00F, 0.74F, BODY);
        box(pose, solid, -0.90F, 0.82F, -0.90F, 0.90F, 1.68F, 0.90F, BODY);
        box(pose, solid, -0.64F, 0.50F, -0.64F, 0.64F, 0.84F, 0.64F, BODY);
        // 弹腹高光条
        box(pose, solid, -0.94F, 1.00F, -0.24F, -0.90F, 1.46F, 0.24F, BODY_LIGHT);
        // 黄色警示带（两段明暗）
        box(pose, solid, -0.92F, 1.20F, -0.92F, 0.92F, 1.32F, 0.92F, HAZARD);
        box(pose, solid, -0.92F, 1.32F, -0.92F, 0.92F, 1.44F, 0.92F, HAZARD_DARK);
        // 四片后掠尾翼
        finX(pose, solid, 1, FIN);
        finX(pose, solid, -1, FIN);
        finZ(pose, solid, 1, FIN);
        finZ(pose, solid, -1, FIN);
        // 弹头紫色星辰能量核心（实体层）
        box(pose, solid, -0.36F, 0.18F, -0.36F, 0.36F, 0.54F, 0.36F, ENERGY);
        box(pose, solid, -0.22F, 0.04F, -0.22F, 0.22F, 0.22F, 0.22F, ENERGY_BRIGHT);

        // 能量核心的加色发光层
        VertexConsumer glow = buffers.getBuffer(SuperbiaRenderTypes.BLACKHOLE_GLOW);
        glowBox(pose, glow, -0.42F, 0.20F, -0.42F, 0.42F, 0.50F, 0.42F, ENERGY_BRIGHT, 150);
        glowBox(pose, glow, -0.94F, 1.28F, -0.94F, 0.94F, 1.37F, 0.94F, ENERGY_BRIGHT, 80);

        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    private static void box(PoseStack pose, VertexConsumer vc, float x0, float y0, float z0,
                            float x1, float y1, float z1, int rgb) {
        Matrix4f m = pose.last().pose();
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        // 顶
        quad(m, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, shade(r, 1.18F), shade(g, 1.18F), shade(b, 1.18F), 255);
        // 底
        quad(m, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, shade(r, 0.55F), shade(g, 0.55F), shade(b, 0.55F), 255);
        // 北 (-Z)
        quad(m, vc, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, shade(r, 0.74F), shade(g, 0.74F), shade(b, 0.74F), 255);
        // 南 (+Z)
        quad(m, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, shade(r, 0.92F), shade(g, 0.92F), shade(b, 0.92F), 255);
        // 西 (-X)
        quad(m, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, shade(r, 0.66F), shade(g, 0.66F), shade(b, 0.66F), 255);
        // 东 (+X)
        quad(m, vc, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, shade(r, 0.86F), shade(g, 0.86F), shade(b, 0.86F), 255);
    }

    private static void glowBox(PoseStack pose, VertexConsumer vc, float x0, float y0, float z0,
                                float x1, float y1, float z1, int rgb, int alpha) {
        Matrix4f m = pose.last().pose();
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        quad(m, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, alpha);
        quad(m, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, alpha);
        quad(m, vc, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, alpha);
        quad(m, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, alpha);
        quad(m, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, alpha);
        quad(m, vc, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, alpha);
    }

    /** X 方向尾翼：在 XY 平面内为后掠四边形，沿 Z 方向有薄厚度。 */
    private static void finX(PoseStack pose, VertexConsumer vc, int sign, int rgb) {
        Matrix4f m = pose.last().pose();
        float t = 0.06F;
        float[][] p = {
                {0.32F * sign, 2.02F},
                {0.32F * sign, 2.56F},
                {1.20F * sign, 2.56F},
                {1.20F * sign, 2.14F}
        };
        prism(m, vc, p, true, t, rgb);
    }

    /** Z 方向尾翼：在 ZY 平面内为后掠四边形，沿 X 方向有薄厚度。 */
    private static void finZ(PoseStack pose, VertexConsumer vc, int sign, int rgb) {
        Matrix4f m = pose.last().pose();
        float t = 0.06F;
        float[][] p = {
                {0.32F * sign, 2.02F},
                {0.32F * sign, 2.56F},
                {1.20F * sign, 2.56F},
                {1.20F * sign, 2.14F}
        };
        prism(m, vc, p, false, t, rgb);
    }

    /** 把 profile[4][2] 沿第三轴挤出厚度 t：alongX=true 时 profile 为 (x,y)，否则为 (z,y)。 */
    private static void prism(Matrix4f m, VertexConsumer vc, float[][] p, boolean alongX, float t, int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float a0 = p[i][0];
            float y0 = p[i][1];
            float a1 = p[j][0];
            float y1 = p[j][1];
            if (alongX) {
                quad(m, vc, a0, y0, t, a1, y1, t, a1, y1, -t, a0, y0, -t,
                        shade(r, 0.95F), shade(g, 0.95F), shade(b, 0.95F), 255);
                quad(m, vc, a0, y0, -t, a1, y1, -t, a1, y1, t, a0, y0, t,
                        shade(r, 0.68F), shade(g, 0.68F), shade(b, 0.68F), 255);
            } else {
                quad(m, vc, t, y0, a0, t, y1, a1, -t, y1, a1, -t, y0, a0,
                        shade(r, 0.95F), shade(g, 0.95F), shade(b, 0.95F), 255);
                quad(m, vc, -t, y0, a0, -t, y1, a1, t, y1, a1, t, y0, a0,
                        shade(r, 0.68F), shade(g, 0.68F), shade(b, 0.68F), 255);
            }
        }
    }

    private static int shade(int c, float factor) {
        return Math.min(255, Math.max(0, Math.round(c * factor)));
    }

    private static void quad(Matrix4f m, VertexConsumer c,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             int r, int g, int b, int a) {
        c.addVertex(m, ax, ay, az).setColor(r, g, b, a);
        c.addVertex(m, bx, by, bz).setColor(r, g, b, a);
        c.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
        c.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
    }
}
