package com.superbia.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.superbia.Superbia;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 视差星空用的 RenderType（**无纹理**，纯程序化着色器）。
 *
 * 之前自定义 RenderType 失败的原因是 TextureStateShard 绑不上 Sampler0；
 * 这版着色器不采样任何贴图，因此该问题与我们已经无关。
 */
public final class SuperbiaRenderTypes {
    private SuperbiaRenderTypes() {}

    /** 刀身遮罩（仅作为几何/生成的参考；运行时不再采样）。 */
    public static final ResourceLocation BLADE_MASK = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_sword_blade_mask.png");

    /** 贴图版星空（保留为回退方案；当前未使用）。 */
    public static final ResourceLocation STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_sword_stars.png");

    /** 骄傲锭的星空叠加贴图（128x6144，48 帧，横向流动）。 */
    public static final ResourceLocation INGOT_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_ingot_stars.png");

    /** 地壳崩坏之镐：镐头星空叠加贴图（192x9216，48 帧，横向流动）。 */
    public static final ResourceLocation PICKAXE_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_pickaxe_stars.png");

    /** 地壳崩坏之斧：斧刃星空叠加贴图（192x9216，48 帧）。 */
    public static final ResourceLocation AXE_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_axe_stars.png");

    /** 大地重塑之铲：铲头星空叠加贴图（192x9216，48 帧）。 */
    public static final ResourceLocation SHOVEL_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_shovel_stars.png");

    /** 绿洲再临之锄：锄刃星空叠加贴图（192x9216，48 帧）。 */
    public static final ResourceLocation HOE_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_hoe_stars.png");

    /** 傲慢之弓：弓身星空叠加贴图（192x9216，48 帧）。 */
    public static final ResourceLocation BOW_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_bow_stars.png");

    /**
     * 黑洞核心球体：纯色（POSITION_COLOR）不透明渲染，不需要贴图。
     * 用实体光照会变暗/变亮，这里直接关闭光照影响。
     */
    public static final RenderType BLACKHOLE_CORE = RenderType.create(
            "superbia_blackhole_core",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    /** 吸积盘（紫色叠加发光）：加色混合、不写深度。 */
    public static final RenderType BLACKHOLE_GLOW = RenderType.create(
            "superbia_blackhole_glow",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            2048,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    /** 太虚本源之粒的星空叠加层。 */
    public static final ResourceLocation NUGGET_STAR_OVERLAY = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/item/superbia_nugget_stars.png");

    public static final RenderType COSMIC = RenderType.create(
            "superbia_cosmic",
            DefaultVertexFormat.BLOCK,
            VertexFormat.Mode.QUADS,
            // 88 个四边形（44 格 x 正反两片）x 4 顶点 x 32 字节 ≈ 11 KB；
            // 之前只给 1024，结果只有尖端的几格被画出来（表现为品红只出现一丝）。
            16384,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.COSMIC))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    // 只写颜色：叠加层不参与遮挡，也不会挡住后面的实体
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));
}
