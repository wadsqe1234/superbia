package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.client.SuperbiaRenderTypes;
import com.superbia.entity.BlackHole;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 黑洞渲染器：**程序化球体**，不依赖任何贴图。
 *
 * <p>结构（由内到外）：</p>
 * <ol>
 *   <li><b>核心</b>：UV 球（半径 0.9，直径约 1.8 格 ≈ 玩家身高），近黑色；</li>
 *   <li><b>吸积盘</b>：两圈绕球旋转的紫色四边形环，叠加混合，越靠外越淡。</li>
 * </ol>
 *
 * <p>全部使用 {@code POSITION_COLOR} 顶点格式的自定义 RenderType（见
 * {@link SuperbiaRenderTypes#BLACKHOLE_CORE} / {@link SuperbiaRenderTypes#BLACKHOLE_GLOW}），
 * 所以既不需要贴图，也不会受光照影响。</p>
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHole> {

    private static final int STACKS = 12;
    private static final int SLICES = 16;

    public BlackHoleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(BlackHole entity) {
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(BlackHole entity, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        float age = entity.tickCount + partialTick;
        pose.pushPose();

        // 轻微脉动：让它看起来"活着"
        float pulse = 1.0F + Mth.sin(age * 0.35F) * 0.04F;
        float r = BlackHole.VISUAL_RADIUS * pulse;

        // ── 核心球体（近黑） ──
        VertexConsumer core = buffers.getBuffer(SuperbiaRenderTypes.BLACKHOLE_CORE);
        sphere(pose.last().pose(), core, r, 6, 4, 12, 255);

        // ── 吸积盘（两圈，反向旋转） ──
        VertexConsumer glow = buffers.getBuffer(SuperbiaRenderTypes.BLACKHOLE_GLOW);
        ring(pose.last().pose(), glow, r * 1.35F, r * 1.65F, 0.18F, age * 0.12F, 150, 90, 235, 120);
        ring(pose.last().pose(), glow, r * 1.9F, r * 2.25F, 0.10F, -age * 0.08F, 95, 45, 190, 80);

        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, packedLight);
    }

    /** 由 stack/slice 生成的球面（四边形）。 */
    private static void sphere(Matrix4f m, VertexConsumer c, float radius,
                               int cr, int cg, int cb, int ca) {
        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (Math.PI * i / STACKS);
            float phi1 = (float) (Math.PI * (i + 1) / STACKS);
            for (int j = 0; j < SLICES; j++) {
                float th0 = (float) (Math.PI * 2 * j / SLICES);
                float th1 = (float) (Math.PI * 2 * (j + 1) / SLICES);

                float[] p00 = sph(radius, phi0, th0);
                float[] p10 = sph(radius, phi1, th0);
                float[] p11 = sph(radius, phi1, th1);
                float[] p01 = sph(radius, phi0, th1);

                quad(m, c, p00, p10, p11, p01, cr, cg, cb, ca);
            }
        }
    }

    /** 水平圆环带（吸积盘）。 */
    private static void ring(Matrix4f m, VertexConsumer c, float inner, float outer,
                             float halfThickness, float rotation,
                             int cr, int cg, int cb, int ca) {
        final int seg = 32;
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (Math.PI * 2 * i / seg) + rotation;
            float a1 = (float) (Math.PI * 2 * (i + 1) / seg) + rotation;

            float[] p0 = {(float) Math.cos(a0) * inner, -halfThickness, (float) Math.sin(a0) * inner};
            float[] p1 = {(float) Math.cos(a0) * outer, -halfThickness, (float) Math.sin(a0) * outer};
            float[] p2 = {(float) Math.cos(a1) * outer, halfThickness, (float) Math.sin(a1) * outer};
            float[] p3 = {(float) Math.cos(a1) * inner, halfThickness, (float) Math.sin(a1) * inner};

            // 外侧更透明，形成盘面渐隐
            quad(m, c, p0, p1, p2, p3, cr, cg, cb, ca);
        }
    }

    private static float[] sph(float radius, float phi, float theta) {
        return new float[]{
                radius * Mth.sin(phi) * Mth.cos(theta),
                radius * Mth.cos(phi),
                radius * Mth.sin(phi) * Mth.sin(theta)
        };
    }

    private static void quad(Matrix4f m, VertexConsumer c,
                             float[] a, float[] b, float[] d, float[] e,
                             int r, int g, int bl, int alpha) {
        c.addVertex(m, a[0], a[1], a[2]).setColor(r, g, bl, alpha);
        c.addVertex(m, b[0], b[1], b[2]).setColor(r, g, bl, alpha);
        c.addVertex(m, d[0], d[1], d[2]).setColor(r, g, bl, alpha);
        c.addVertex(m, e[0], e[1], e[2]).setColor(r, g, bl, alpha);
    }
}
