package com.superbia.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.superbia.Superbia;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * 物品星空覆层用到的贴图路径与 RenderType。
 *
 * <p>覆层走**烘焙**方案：星空图是 192x9216 的 48 帧竖条，形状（只有头部有星点）
 * 已经按 16x16 遮罩离线烘焙进 alpha，运行时用原版 {@code RenderType.entityTranslucent}
 * 单纹理叠加即可，不需要着色器或第二张纹理。</p>
 *
 * <p>遮罩本身不再随 jar 发布，作为再生源保存在仓库外的
 * {@code tools/pixelbake/masks/}，由 {@code stars_apply_mask.py} 合成星空图。</p>
 */
public final class SuperbiaRenderTypes {
    private SuperbiaRenderTypes() {}

    /** 剑身星空图（192x9216，48 帧；形状已按遮罩烘焙进 alpha）。 */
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

    // ------------------------------------------------------------------ 球面采样星空
    /** 一个遮罩对应一个 RenderType：矩形等 uniform 是逐物品的，不能共用实例。 */
    private static final Map<ResourceLocation, RenderType> COSMIC_SHELLS = new HashMap<>();

    /**
     * 球面采样星空的 RenderType（图集单采样：母题 + 遮罩）。
     *
     * <p>物品的 uniform（贴图矩形、遮罩矩形、母题矩形）与相机参数都在
     * {@link CosmicUniforms} 里下发：它挂在 outputState 上——按原版
     * {@code CompositeState} 的固定顺序，outputState 在 shaderState **之后**执行，
     * 此时程序已经绑定，{@code Uniform.set} 才会打到正确的 program 上。</p>
     */
    public static RenderType cosmicShell(ResourceLocation mask, float[] spriteRect) {
        return COSMIC_SHELLS.computeIfAbsent(mask, m -> {
            CosmicUniforms uniforms = new CosmicUniforms(m, spriteRect);
            return RenderType.create(
                    "superbia_cosmic_shell_" + Integer.toHexString(m.hashCode()),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.COSMIC_SHELL))
                            // 单采样器：物品 sprite 与母题都在方块图集里
                            .setTextureState(RenderStateShard.BLOCK_SHEET)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .setCullState(RenderStateShard.NO_CULL)
                            // 深度测试保持开启（保留被前方实体遮挡的正确关系）；
                            // 与底图共面靠顶点着色器里的微小深度偏移解决。
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setOutputState(new RenderStateShard.OutputStateShard(
                                    "superbia_cosmic_uniforms", uniforms, () -> {}))
                            .createCompositeState(false));
        });
    }
}
