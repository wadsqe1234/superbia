package com.superbia.client.model;

import com.superbia.client.SuperbiaShaderUniforms;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;

import java.util.List;

/**
 * 一次物品星空覆层提交所需的全部数据（由 {@link CosmicOverlayItemModel} 在 {@code update} 阶段生成，
 * 交给 {@link CosmicOverlayRenderer} 在帧提交阶段使用）。
 *
 * @param renderType 该遮罩对应的星空覆层 RenderType（cosmic_shell 或 origin_celestial）
 * @param quads      覆层几何：与原版 {@code ItemModelGenerator.bakeExtrudedSprite} 同法的物品网格（0..16 平面、z 7.5..8.5、正/背面与像素边缘挤出侧面），与底图逐顶点重合
 * @param spriteRect 物品 sprite 在 items 图集中的矩形 (u0, v0, du, dv)
 * @param maskRect   遮罩 sprite 在方块图集中的矩形 (u0, v0, du, dv)
 * @param time       墙钟秒（与旧 {@code CosmicUniforms} 的 time 表达式一致）
 * @param yaw        主相机 yaw（度）
 * @param pitch      主相机 pitch（度）
 * @param guiMode    1 = 正交投影（物品栏 GUI），0 = 世界/手持
 * @param effect     本次提交使用的着色器族（cosmic_shell 或 origin_celestial）
 */
public record CosmicOverlayArgument(
        RenderType renderType,
        List<BakedQuad> quads,
        float[] spriteRect,
        float[] maskRect,
        float time,
        float yaw,
        float pitch,
        float guiMode,
        SuperbiaShaderUniforms.Effect effect) {

    /** 兼容旧调用：默认使用普通物品星空（cosmic_shell）着色器族。 */
    public CosmicOverlayArgument(RenderType renderType, List<BakedQuad> quads, float[] spriteRect,
                                 float[] maskRect, float time, float yaw, float pitch, float guiMode) {
        this(renderType, quads, spriteRect, maskRect, time, yaw, pitch, guiMode,
                SuperbiaShaderUniforms.Effect.COSMIC_SHELL);
    }

    /**
     * 把本物品的参数写进 {@code renderType} 对应的 UBO 切片（cosmic_shell / origin_celestial 着色器族，useMask/glow 不用）。
     * 必须在 {@code RenderType.draw} 之前调用——目标在特殊模型渲染器的 {@code submit} 阶段、绘制前调用。
     */
    public void applyUniforms() {
        SuperbiaShaderUniforms.set(
                this.renderType,
                this.effect,
                this.time,
                this.yaw,
                this.pitch,
                1.0F,
                this.guiMode,
                0.0F,
                0.0F,
                this.spriteRect,
                this.maskRect);
    }
}
