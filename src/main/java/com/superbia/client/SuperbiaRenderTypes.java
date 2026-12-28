package com.superbia.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.superbia.Superbia;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Superbia 自定义外观用到的贴图路径与 RenderType（目标 26.1.2，真实着色器版）。
 *
 * <h2>目标 26.1.2 的 RenderType 模型</h2>
 * <p>旧 1.21.1 的 {@code RenderType.create(name, format, mode, bufferSize, ..., CompositeState)} +
 * {@code RenderStateShard} 整套状态已删除。目标 {@code RenderType.create(String, RenderSetup)} 只接受
 * “一条 {@link RenderPipeline}（含着色器、混合、深度、剔除、顶点格式）+ 贴图/输出目标/分层/缓冲/排序等批次设置”。</p>
 *
 * <p>本类所有自定义外观 RenderType 都由 {@link SuperbiaShaders} 在客户端启动期
 * （{@code RegisterRenderPipelinesEvent}）注册的管线惰性构造：首次调用工厂方法时 {@code SuperbiaShaders} 的字段已经赋值。
 * 贴图在 {@code RenderSetup.getTextures()} 里按 {@link Identifier} **每次 draw 现查 TextureManager**，
 * 因此资源重载后无需重建 RenderType；RenderType 实例按贴图/遮罩缓存（{@code RenderType} 的相等性是身份相等）。</p>
 *
 * <h2>各效果对应的旧状态（逐项保留）</h2>
 * <ul>
 *   <li>{@link #cosmicArmorVeil()}（旧 {@code COSMIC_ARMOR}，名 {@code superbia_cosmic_armor_arm}）：cosmic_armor 着色器，useMask=0 整片星空，绑定方块图集（不会采样），TRANSLUCENT、LEQUAL 不写深度、不剔除，缓冲 256、sortOnUpload。</li>
 *   <li>{@link #cosmicArmor(Identifier)}：cosmic_armor 着色器 + 绑定遮罩贴图 {@code Sampler0}（useMask=2，按贴图 alpha 逐像素出星），TRANSLUCENT、LEQUAL 不写深度、不剔除、{@code VIEW_OFFSET_Z_LAYERING}，缓冲 256、sortOnUpload。盔甲外层/内层/背翼各按贴图缓存。</li>
 *   <li>{@link #wingGlow(Identifier)}：wing 着色器（LIGHTNING 加色、不写深度）、{@code VIEW_OFFSET_Z_LAYERING}，缓冲 256、sortOnUpload。</li>
 *   <li>{@link #wingBase(Identifier)}：wing 着色器（TRANSLUCENT、写深度），{@code VIEW_OFFSET_Z_LAYERING}，缓冲 256、sortOnUpload。</li>
 *   <li>{@link #nukeGlow()}：nuke_fx 着色器（LIGHTNING 加色、不写深度），绑定 {@link #NUKE_GLOW_TEX}，缓冲 16384、sortOnUpload。</li>
 *   <li>{@link #darkShieldFilm()}：energy_shield 着色器（TRANSLUCENT、不写深度、不剔除），无贴图，缓冲 8192、sortOnUpload。</li>
 *   <li>{@link #cosmicShell(Identifier, float[])}：cosmic_shell 着色器，绑定方块图集 {@code Sampler0}（遮罩 alpha 门控），TRANSLUCENT、LEQUAL 不写深度、不剔除，缓冲 256、sortOnUpload；按遮罩缓存，每物品的 spriteRect/maskRect 经 {@link SuperbiaShaderUniforms} 下发。</li>
 * </ul>
 */
public final class SuperbiaRenderTypes {
    private SuperbiaRenderTypes() {
    }

    /** 方块图集纹理标识（= 已过时的 {@code TextureAtlas.LOCATION_BLOCKS} 同值）。星空遮罩 sprite 拼在这张图集里。 */
    public static final Identifier BLOCK_ATLAS = Identifier.withDefaultNamespace("textures/atlas/blocks.png");

    // ------------------------------------------------------------------ 黑洞（原版顶点色管线，与旧线等价）

    /** 旧 {@code BLACKHOLE_CORE}：原版 {@code core/position_color}，不混合、写深度、不剔除。 */
    private static final RenderPipeline BLACKHOLE_CORE_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, "pipeline/blackhole_core"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
            .withCull(false)
            .build();

    /** 旧 {@code BLACKHOLE_GLOW}：原版 {@code core/position_color}，LIGHTNING 加色、不写深度。 */
    private static final RenderPipeline BLACKHOLE_GLOW_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, "pipeline/blackhole_glow"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();

    /** 黑洞核心球体：纯色（POSITION_COLOR）不透明渲染，不需要贴图。 */
    public static final RenderType BLACKHOLE_CORE = RenderType.create("superbia_blackhole_core",
            RenderSetup.builder(BLACKHOLE_CORE_PIPELINE)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(1536)
                    .sortOnUpload()
                    .createRenderSetup());

    /** 吸积盘（紫色叠加发光）：顶点色加色混合（LIGHTNING）、只读深度不写、不剔除；缓冲 2048。 */
    public static final RenderType BLACKHOLE_GLOW = RenderType.create("superbia_blackhole_glow",
            RenderSetup.builder(BLACKHOLE_GLOW_PIPELINE)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(2048)
                    .sortOnUpload()
                    .createRenderSetup());

    // ------------------------------------------------------------------ 贴图标识符（路径保持旧线）

    /** 盔甲星空的像素格遮罩（外层：头盔 / 胸甲 / 靴），默认预设 accent。 */
    public static final Identifier STAR_CELLS_OUTER = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_star_cells_accent_1.png");

    /** 盔甲星空的像素格遮罩（内层：护腿），与 {@link #STAR_CELLS_OUTER} 成对切换。 */
    public static final Identifier STAR_CELLS_INNER = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_star_cells_accent_2.png");

    /** 物品栏预览专用外层遮罩（旧线默认与世界上同一套，保留别名关系）。 */
    public static final Identifier STAR_CELLS_GUI_OUTER = STAR_CELLS_OUTER;

    /** 物品栏预览专用内层遮罩（旧线默认与世界上同一套，保留别名关系）。 */
    public static final Identifier STAR_CELLS_GUI_INNER = STAR_CELLS_INNER;

    /** 烟雾/星云图集：256×256，4×4 张 64×64 柔和噪声烟团。 */
    public static final Identifier NUKE_SMOKE_TEX = Identifier.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_smoke.png");

    /** 等离子辉光图集：白炽核心 + 日冕环 + 丝状射线。 */
    public static final Identifier NUKE_GLOW_TEX = Identifier.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_glow.png");

    // ------------------------------------------------------------------ cosmic_armor 着色器族

    /** 第一人称手臂 / 皮肤罩层（useMask=0，整片星空，不采样遮罩）。惰性单例。 */
    private static RenderType cosmicArmorVeil;

    /**
     * 第一人称手臂 / 皮肤罩层用的星空 RenderType（旧 {@code COSMIC_ARMOR}，名 {@code superbia_cosmic_armor_arm}）。
     * cosmic_armor 着色器 + useMask=0 整片出星空；Sampler0 绑定方块图集（该分支不采样，仅为满足管线 Sampler0 声明）。
     */
    public static RenderType cosmicArmorVeil() {
        if (cosmicArmorVeil == null) {
            cosmicArmorVeil = RenderType.create("superbia_cosmic_armor_arm",
                    RenderSetup.builder(SuperbiaShaders.COSMIC_ARMOR)
                            .withTexture("Sampler0", BLOCK_ATLAS)
                            .setOutputTarget(OutputTarget.MAIN_TARGET)
                            .bufferSize(256)
                            .sortOnUpload()
                            .createRenderSetup());
        }
        return cosmicArmorVeil;
    }

    /** 按贴图缓存（外层 layer_1 / 内层 layer_2 / 背翼遮罩各一个），与旧线相同的缓存键与命名。 */
    private static final Map<Identifier, RenderType> COSMIC_ARMOR_SURFACES = new HashMap<>();

    /**
     * 盔甲表面/背翼星空覆层：cosmic_armor 着色器（useMask=2，直接采样绑定贴图 alpha 作像素格遮罩，程序化星点 +
     * 暗蓝底 + GUI 加速分支），共面叠加在盔甲/背翼之上，LEQUAL + 仅写颜色不写深度 + VIEW_OFFSET_Z_LAYERING + 不剔除。
     * 缓冲 256、sortOnUpload，与旧线一致。
     */
    public static RenderType cosmicArmor(Identifier armorTexture) {
        return COSMIC_ARMOR_SURFACES.computeIfAbsent(armorTexture, tex -> RenderType.create(
                "superbia_cosmic_armor_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(SuperbiaShaders.COSMIC_ARMOR)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    // ------------------------------------------------------------------ wing 着色器族

    private static final Map<Identifier, RenderType> WING_GLOWS = new HashMap<>();

    /**
     * 背翼亮边层：wing 着色器（贴图 rgb × 顶点 rgb、带 64×64 像素格 alpha 溶解阈值）+ LIGHTNING 加色混合、
     * 只写颜色不写深度、LEQUAL、不剔除、VIEW_OFFSET_Z_LAYERING；缓冲 256、sortOnUpload。
     */
    public static RenderType wingGlow(Identifier glowTexture) {
        return WING_GLOWS.computeIfAbsent(glowTexture, tex -> RenderType.create(
                "superbia_wing_glow_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(SuperbiaShaders.WING_GLOW)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    private static final Map<Identifier, RenderType> WING_BASES = new HashMap<>();

    /**
     * 背翼底面：wing 着色器 + TRANSLUCENT 混合、写颜色+深度（COLOR_DEPTH_WRITE）、LEQUAL、不剔除、
     * VIEW_OFFSET_Z_LAYERING，顶点 alpha 作像素溶解进度；缓冲 256、sortOnUpload。
     */
    public static RenderType wingBase(Identifier maskTexture) {
        return WING_BASES.computeIfAbsent(maskTexture, tex -> RenderType.create(
                "superbia_wing_base_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(SuperbiaShaders.WING_BASE)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    // ------------------------------------------------------------------ 暗物质能量护盾薄膜

    private static RenderType darkShieldFilm;

    /**
     * 暗物质能量护盾薄膜：energy_shield 着色器（暗紫底 + 菲涅尔边缘 + 六边形晶格 + 上行扫波 + 星点火花，
     * time 由 {@link SuperbiaShaderUniforms} 下发）+ TRANSLUCENT、只写颜色不写深度、LEQUAL、不剔除，
     * 无纹理，缓冲 8192、sortOnUpload。
     */
    public static RenderType darkShieldFilm() {
        if (darkShieldFilm == null) {
            darkShieldFilm = RenderType.create("superbia_dark_shield_film",
                    RenderSetup.builder(SuperbiaShaders.SHIELD)
                            .setOutputTarget(OutputTarget.MAIN_TARGET)
                            .bufferSize(8192)
                            .sortOnUpload()
                            .createRenderSetup());
        }
        return darkShieldFilm;
    }

    // ------------------------------------------------------------------ 湮灭弹辉光

    private static RenderType nukeGlow;

    /**
     * 湮灭弹辉光层：nuke_fx 着色器（glow=1：2 层值噪声 fbm + 图集自身明暗生成流动等离子丝/丝状侵蚀，
     * time/glow 由 {@link SuperbiaShaderUniforms} 下发）+ {@link #NUKE_GLOW_TEX}，LIGHTNING 加色、只写颜色不写深度、
     * LEQUAL、不剔除；缓冲 16384、sortOnUpload。顶点格式 POSITION_COLOR_TEX_LIGHTMAP（Position/Color/UV0/UV2）。
     */
    public static RenderType nukeGlow() {
        if (nukeGlow == null) {
            nukeGlow = RenderType.create("superbia_nuke_glow",
                    RenderSetup.builder(SuperbiaShaders.NUKE_GLOW)
                            .withTexture("Sampler0", NUKE_GLOW_TEX)
                            .setOutputTarget(OutputTarget.MAIN_TARGET)
                            .bufferSize(16384)
                            .sortOnUpload()
                            .createRenderSetup());
        }
        return nukeGlow;
    }

    // ------------------------------------------------------------------ 物品星空覆层（cosmic_shell）

    /** 一个遮罩对应一个 RenderType（缓存键只用 mask，与旧线一致）。 */
    private static final Map<Identifier, RenderType> COSMIC_SHELLS = new HashMap<>();

    /**
     * 物品球面采样星空的 RenderType：cosmic_shell 着色器 + 绑定方块图集 {@code Sampler0}（遮罩 alpha 门控采样），
     * TRANSLUCENT、LEQUAL 不写深度、不剔除，缓冲 256、sortOnUpload。名称沿用旧线
     * {@code superbia_cosmic_shell_<hash>}。
     *
     * <p>逐物品参数（物品 sprite 矩形、遮罩矩形、time/yaw/pitch/guiMode/opacity）在提交阶段经
     * {@link SuperbiaShaderUniforms#set(RenderType, SuperbiaShaderUniforms.Effect, float, float, float, float, float, float, float, float[], float[])}
     * 写入该 RenderType 的切片。{@code spriteRect} 参数保留旧签名；实际值由 {@code CosmicOverlayArgument} 逐次下发。</p>
     */
    public static RenderType cosmicShell(Identifier mask, float[] spriteRect) {
        return COSMIC_SHELLS.computeIfAbsent(mask, m -> RenderType.create(
                "superbia_cosmic_shell_" + Integer.toHexString(m.hashCode()),
                RenderSetup.builder(SuperbiaShaders.COSMIC_SHELL)
                        .withTexture("Sampler0", BLOCK_ATLAS)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    /** 本源核心“群星万象”专用覆层 RenderType 缓存（按遮罩区分，与 {@link #COSMIC_SHELLS} 分开）。 */
    private static final Map<Identifier, RenderType> CELESTIAL_SHELLS = new HashMap<>();

    /**
     * 本源核心的“群星万象”覆层 RenderType：与 {@link #cosmicShell(Identifier, float[])} 完全同一套
     * 方块图集单采样 + 半透明 + LEQUAL 不写深度 + 不剔除的覆层机制，仅把管线换成
     * {@link SuperbiaShaders#ORIGIN_CELESTIAL}（多色恒星 + 双黑洞 + 视角差速旋转）。
     */
    public static RenderType celestialShell(Identifier mask, float[] spriteRect) {
        return CELESTIAL_SHELLS.computeIfAbsent(mask, m -> RenderType.create(
                "superbia_origin_celestial_" + Integer.toHexString(m.hashCode()),
                RenderSetup.builder(SuperbiaShaders.ORIGIN_CELESTIAL)
                        .withTexture("Sampler0", BLOCK_ATLAS)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    /**
     * 当前是否在正交投影下（物品栏等 GUI）。
     *
     * <p>旧线读 {@code RenderSystem.getProjectionMatrix().m33() > 0.5F}（透视 m33=0、正交 m33=1）。目标
     * {@code RenderSystem.getProjectionMatrix()} 已不返回矩阵，只保留投影矩阵缓冲与显式类型
     * {@link RenderSystem#getProjectionType()}，因此改为按类型判断。</p>
     */
    public static boolean isOrthographic() {
        return RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
    }
}
