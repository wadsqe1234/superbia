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
 * 物品星空覆层、盔甲/背翼星空、黑洞、湮灭弹与暗物质护盾用到的贴图路径和 RenderType（目标 26.1.2 适配版）。
 *
 * <h2>旧线 → 目标线的根本变化（为什么不是逐行移植）</h2>
 * <ul>
 *   <li>旧 1.21.1 的 {@code RenderStateShard}/{@code CompositeState}/{@code ShaderStateShard}/{@code OutputStateShard}
 *       在目标均已移除；目标 {@code RenderType.create(String, RenderSetup)} 只接受一条已构建的 {@link RenderPipeline}
 *       加贴图/输出目标/分层/缓冲等批次设置（见 {@code net.minecraft.client.renderer.rendertype.RenderSetup}）。</li>
 *   <li>旧 {@code SuperbiaShaders} 在 {@code RegisterShadersEvent} 里用 {@code new ShaderInstance(...)} 注册 5 个自定义
 *       GLSL 程序。目标没有 {@code ShaderInstance}/{@code RegisterShadersEvent}；{@code ShaderManager} 只按
 *       {@code RenderPipeline} 的 shader {@link Identifier} 读取 {@code assets/<ns>/shaders/<path>.vsh/.fsh} 并把源码原样
 *       交给 GL，{@code GlProgram.setupUniforms} 只识别 {@code layout(std140)} UBO（{@code DynamicTransforms}/{@code Projection}/
 *       {@code Fog}/{@code Globals}/{@code Lighting} 等）与 sampler。</li>
 *   <li>随包的旧着色器（{@code assets/superbia/shaders/core/cosmic_shell, cosmic_armor, wing, nuke_fx, energy_shield}）
 *       仍是 {@code #version 150} + 裸 {@code uniform mat4 ModelViewMat/ProjMat} + 裸 {@code uniform float time/yaw/pitch/
 *       opacity/guiMode/glow/useMask} + 裸 {@code uniform vec4 spriteRect/maskRect}。目标矩阵只存在于 UBO 里，这些裸 uniform
 *       没有任何绑定路径（矩阵恒为 0 → 顶点落不到屏幕）；JSON 也不再被目标 {@code ShaderManager} 读取。三个文件的交付范围
 *       不允许改写资源或新增 {@code #version 330} 着色器，所以旧 GLSL <b>不能</b>直接挂到目标管线上，原样保留但不再被引用。</li>
 * </ul>
 *
 * <h2>目标替代：全部只用原版核心着色器</h2>
 * {@link #unlitTextured} 用原版 {@code core/position_tex_color}（{@code fragColor = texture(Sampler0, UV0) * Color * ColorModulator}，
 * 无光照、无雾、无 lightmap），{@link #unlitColored} 用原版 {@code core/position_color}（{@code vertexColor * ColorModulator}）。
 * 两条都只依赖 {@code MATRICES_PROJECTION_SNIPPET}（{@code DynamicTransforms}+{@code Projection}），由目标
 * {@code RenderType.draw(MeshData)} 在每次立即绘制时绑定。顶点格式沿用旧 RenderType 的对应物：旧 {@code NEW_ENTITY}
 * 在目标改名为 {@link DefaultVertexFormat#ENTITY}（Position/Color/UV0/UV1/UV2/Normal）；原版着色器只读取其中自己声明的
 * Position/Color/UV0，多出的 UV1/UV2/Normal 仍写入顶点缓冲但被忽略（等价于旧自定义着色器同样忽略 lightmap/overlay/normal）。
 * 这是<b>静态贴图/顶点色的温和近似</b>，不是旧程序化星空、像素溶解、fbm 等离子或菲涅尔晶格的等价实现；
 * 每个类型的具体差异见各处注释，逐像素观感未实机验证。
 */
public final class SuperbiaRenderTypes {
    private SuperbiaRenderTypes() {
    }

    /**
     * 方块图集纹理标识。与目标已标记 {@code @Deprecated} 的 {@code TextureAtlas.LOCATION_BLOCKS} 同值
     * （{@code minecraft:textures/atlas/blocks.png}）；目标 {@code AtlasManager} 仍以该纹理 id 注册方块图集，
     * {@code RenderSetup.withTexture} 按纹理 id 从 {@code TextureManager} 取它的 {@code GpuTextureView}。
     * 这里直接写值以免引用过时常量，同时保持旧线 {@code BLOCK_SHEET} 的绑定对象不变。
     */
    private static final Identifier BLOCK_ATLAS = Identifier.withDefaultNamespace("textures/atlas/blocks.png");

    // ------------------------------------------------------------------ 目标 26 私有管线（只由本类与 SuperbiaShaders 引用）

    /**
     * 原版 {@code core/position_tex_color} + 指定顶点格式/混合/深度写入；LEQUAL 深度测试、不剔除、无雾、无光照。
     * {@code depthWrite=false} 对应旧 {@code COLOR_WRITE}（写 RGBA、不写深度）；{@code true} 对应旧 {@code COLOR_DEPTH_WRITE}。
     */
    private static RenderPipeline unlitTextured(String path, VertexFormat format, BlendFunction blend, boolean depthWrite) {
        return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, path))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withSampler("Sampler0")
                .withColorTargetState(new ColorTargetState(blend))
                .withVertexFormat(format, VertexFormat.Mode.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, depthWrite))
                .withCull(false)
                .build();
    }

    /**
     * 原版 {@code core/position_color} + 指定顶点格式/混合/深度写入；LEQUAL 深度测试、不剔除。
     * {@code blend == null} 表示旧 {@code NO_TRANSPARENCY}（关闭混合，{@link ColorTargetState#DEFAULT}）。
     */
    private static RenderPipeline unlitColored(String path, VertexFormat format, BlendFunction blend, boolean depthWrite) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(Superbia.MODID, path))
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withVertexFormat(format, VertexFormat.Mode.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, depthWrite))
                .withCull(false);
        return builder.withColorTargetState(blend == null ? ColorTargetState.DEFAULT : new ColorTargetState(blend)).build();
    }

    /**
     * 旧 {@code COSMIC_SHELL}（16 层球面采样的程序化星空）的替代管线。实际由 {@code cosmicShell(...)} 的 RenderType 使用；
     * 经 {@link SuperbiaShaders#COSMIC_SHELL} 暴露。状态：ENTITY 格式、TRANSLUCENT 混合、只读深度不写、双面。
     */
    static final RenderPipeline COSMIC_SHELL_PIPELINE = unlitTextured(
            "pipeline/cosmic_shell_fallback", DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, false);

    /**
     * 旧 {@code COSMIC_ARMOR}（盔甲/皮肤/背翼的程序化星空与像素格遮罩）的替代管线；{@link #COSMIC_ARMOR} 与
     * {@link #cosmicArmor(Identifier)} 共用。状态：ENTITY 格式、TRANSLUCENT 混合、只读深度不写、双面。
     * 经 {@link SuperbiaShaders#COSMIC_ARMOR} 暴露。
     */
    static final RenderPipeline COSMIC_ARMOR_PIPELINE = unlitTextured(
            "pipeline/cosmic_armor_fallback", DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, false);

    /**
     * 旧 {@code WING} 用在背翼底面（{@link #wingBase(Identifier)}）时的替代管线：ENTITY 格式、TRANSLUCENT 混合、
     * LEQUAL 深度测试并写深度（旧 {@code COLOR_DEPTH_WRITE}）、双面。经 {@link SuperbiaShaders#WING} 暴露。
     */
    static final RenderPipeline WING_BASE_PIPELINE = unlitTextured(
            "pipeline/wing_base_fallback", DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, true);

    /**
     * 旧 {@code WING} 用在背翼亮边（{@link #wingGlow(Identifier)}）时的加色变体：ENTITY 格式、LIGHTNING（SRC_ALPHA, ONE）
     * 混合、只读深度不写、双面。旧线两种用途共用一个 GLSL、只换 CompositeState，目标一条 RenderPipeline 只能有一种
     * ColorTargetState/DepthStencilState，因此拆成两条；旧 {@code SuperbiaShaders.WING} 只指向底面那条主变体。
     */
    static final RenderPipeline WING_GLOW_PIPELINE = unlitTextured(
            "pipeline/wing_glow_fallback", DefaultVertexFormat.ENTITY, BlendFunction.LIGHTNING, false);

    /** 旧 {@code NUKE_SMOKE}：原版带纹理路径的替代，见 {@link #NUKE_SMOKE}。 */
    static final RenderPipeline NUKE_SMOKE_PIPELINE = unlitTextured(
            "pipeline/nuke_smoke_fallback", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, BlendFunction.TRANSLUCENT, false);

    /** 旧 {@code NUKE_GLOW}（自定义 {@code nuke_fx}，glow=1、加色）的替代管线；经 {@link SuperbiaShaders#NUKE} 暴露。 */
    static final RenderPipeline NUKE_GLOW_PIPELINE = unlitTextured(
            "pipeline/nuke_glow_fallback", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, BlendFunction.LIGHTNING, false);

    /**
     * 旧 {@code SHIELD}（{@code energy_shield} 菲涅尔/六边形晶格/扫波）的替代管线：纯顶点色，无纹理、无光照。
     * 经 {@link SuperbiaShaders#SHIELD} 暴露；由 {@link #DARK_SHIELD_FILM} 使用。
     */
    static final RenderPipeline SHIELD_PIPELINE = unlitColored(
            "pipeline/energy_shield_fallback", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, BlendFunction.TRANSLUCENT, false);

    /** 旧 {@code BLACKHOLE_CORE}：与原版 {@code position_color} 着色器等价的不透明/不混合、写深度的顶点色管线。 */
    static final RenderPipeline BLACKHOLE_CORE_PIPELINE = unlitColored(
            "pipeline/blackhole_core", DefaultVertexFormat.POSITION_COLOR, null, true);

    /** 旧 {@code BLACKHOLE_GLOW}：纯顶点色加色混合、只读深度不写。 */
    static final RenderPipeline BLACKHOLE_GLOW_PIPELINE = unlitColored(
            "pipeline/blackhole_glow", DefaultVertexFormat.POSITION_COLOR, BlendFunction.LIGHTNING, false);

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

    // ------------------------------------------------------------------ 旧 BLACKHOLE_CORE / BLACKHOLE_GLOW 对应物

    /**
     * 黑洞核心球体：纯色（POSITION_COLOR）不透明渲染，不需要贴图。旧线用原版 {@code POSITION_COLOR_SHADER}、关闭混合、
     * 写颜色+深度、不剔除；目标改用自建 {@link #BLACKHOLE_CORE_PIPELINE}（仍是原版 {@code core/position_color}），
     * 行为与旧线预期等价。旧 sortOnUpload=true → {@code sortOnUpload()}；缓冲 1536、不参与 crumbling、无 outline。
     */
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

    // ------------------------------------------------------------------ 旧 COSMIC_ARMOR / cosmicArmor(...) 对应物

    /**
     * 第一人称手臂 / 皮肤罩层用的星空 RenderType（旧线不采样遮罩贴图，整片出星空）。
     *
     * <p>保留旧名 {@code superbia_cosmic_armor_arm}、缓冲 256、sortOnUpload。旧线绑定方块图集并跑 {@code cosmic_armor}
     * 程序化星空；目标改为原版 {@code position_tex_color} 静态贴图回退：把绑定的方块图集按模型 UV 采样、乘顶点色。
     * 因旧着色器本就不读取 Sampler0 做颜色（只对 useMask=2 读 alpha），此回退<b>不产生星空</b>，只会把模型 UV 处的
     * 图集像素以半透明方式叠在皮肤上；仅用于在缺少 #version 330 重写着色器时保持入口与状态可编译、可批处理。</p>
     */
    public static final RenderType COSMIC_ARMOR = RenderType.create("superbia_cosmic_armor_arm",
            RenderSetup.builder(COSMIC_ARMOR_PIPELINE)
                    // 旧 RenderStateShard.BLOCK_SHEET → 目标方块图集纹理（目标常量 LOCATION_BLOCKS 已 @Deprecated，同值见 BLOCK_ATLAS）
                    .withTexture("Sampler0", BLOCK_ATLAS)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(256)
                    .sortOnUpload()
                    .createRenderSetup());

    /** 按贴图缓存（外层 layer_1 / 内层 layer_2 / 背翼遮罩各一个），与旧线相同的缓存键与命名。 */
    private static final Map<Identifier, RenderType> COSMIC_ARMOR_SURFACES = new HashMap<>();

    /**
     * 盔甲表面/背翼星空覆层：旧线跑 {@code cosmic_armor}（useMask=2，直接采样绑定贴图 alpha 作像素格遮罩，程序化星点 +
     * 暗蓝底 + GUI 加速分支），共面叠加在盔甲之上，LEQUAL + 仅写颜色不写深度 + VIEW_OFFSET_Z_LAYERING + 不剔除。
     *
     * <p>目标回退：同一条 {@link #COSMIC_ARMOR_PIPELINE}（原版 {@code position_tex_color}，无光照/无遮罩阈值/无星点），
     * 直接采样传入贴图并乘顶点色。传入的若是 {@link #STAR_CELLS_OUTER}/{@link #STAR_CELLS_INNER} 等遮罩图，
     * 显示的是遮罩图自身的静态纹理（亮格发亮、暗格近乎透明），而不是"仅遮罩像素出星点"；背翼底纹同理只是静态贴图。
     * 混合 TSRC_ALPHA/1-SRC_ALPHA、写 RGBA 不写深度、LEQUAL、双面、VIEW_OFFSET_Z_LAYERING 均按旧线保留；
     * 缓冲 256、原 {@code sortOnUpload=true} 保留。旧 TextureStateShard(tex, blur=false, mipmap=false) 的逐纹理
     * 过滤开关目标 RenderSetup 不再提供，改用 TextureManager 中该纹理自带的 sampler（见 {@code RenderSetup.getTextures}）。</p>
     */
    public static RenderType cosmicArmor(Identifier armorTexture) {
        return COSMIC_ARMOR_SURFACES.computeIfAbsent(armorTexture, tex -> RenderType.create(
                "superbia_cosmic_armor_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(COSMIC_ARMOR_PIPELINE)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    // ------------------------------------------------------------------ 旧 wingGlow(...) / wingBase(...) 对应物

    private static final Map<Identifier, RenderType> WING_GLOWS = new HashMap<>();

    /**
     * 背翼亮边层：旧线用 {@code wing} 着色器（贴图 rgb × 顶点 rgb、带 64×64 像素格 alpha 溶解阈值）+ LIGHTNING 加色混合、
     * 只写颜色不写深度、LEQUAL、不剔除、VIEW_OFFSET_Z_LAYERING。
     *
     * <p>目标回退：{@link #WING_GLOW_PIPELINE}（原版 {@code position_tex_color}）→ 输出 {@code tex.rgb * vertexColor.rgb}
     * 与 {@code tex.a * vertexColor.a}，再加色混合。差异：① 无像素格阈值溶解，顶点 alpha 直接参与乘算并压低加色亮度
     * （旧线顶点 alpha 只做 dissolve，不参与输出 alpha）；② 采样原版着色器的 ColorModulator（正常为白色）。
     * 混合/深度/剔除/分层、缓冲 256、sortOnUpload 与旧线一致。</p>
     */
    public static RenderType wingGlow(Identifier glowTexture) {
        return WING_GLOWS.computeIfAbsent(glowTexture, tex -> RenderType.create(
                "superbia_wing_glow_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(WING_GLOW_PIPELINE)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    private static final Map<Identifier, RenderType> WING_BASES = new HashMap<>();

    /**
     * 背翼底面：旧线用 {@code wing} 着色器 + TRANSLUCENT 混合、写颜色+深度（COLOR_DEPTH_WRITE）、LEQUAL、不剔除、
     * VIEW_OFFSET_Z_LAYERING，顶点 alpha 作像素溶解进度。
     *
     * <p>目标回退：{@link #WING_BASE_PIPELINE}（原版 {@code position_tex_color}），输出贴图×顶点色（含 alpha），
     * 半透明混合并写深度。差异：旧线"顶点 alpha 作溶解阈值、输出 alpha=贴图 alpha"变为"贴图 alpha × 顶点 alpha"的
     * 连续淡入淡出，无像素格溶解；无像素溶解的阶梯感与旧线不同。其余状态、缓冲 256、sortOnUpload 保留。</p>
     */
    public static RenderType wingBase(Identifier maskTexture) {
        return WING_BASES.computeIfAbsent(maskTexture, tex -> RenderType.create(
                "superbia_wing_base_" + Integer.toHexString(tex.hashCode()),
                RenderSetup.builder(WING_BASE_PIPELINE)
                        .withTexture("Sampler0", tex)
                        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                        .setOutputTarget(OutputTarget.MAIN_TARGET)
                        .bufferSize(256)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    // ------------------------------------------------------------------ 旧 DARK_SHIELD_FILM（能量护盾薄膜）

    /**
     * 暗物质能量护盾薄膜（旧线由 {@code DarkMatterShieldEffect} 使用；目标该类已迁到独立的 SubmitCustomGeometry + CPU 顶点色实现，
     * 不再引用本常量，此处仅保留旧公共入口供尚未迁移的调用者/对照）。
     *
     * <p>旧线：{@code energy_shield} 着色器（暗紫底 + 菲涅尔边缘 + 六边形晶格 + 上行扫波 + 星点火花，时间相位来自
     * OutputStateShard 的墙钟秒）+ TRANSLUCENT、只写颜色不写深度、LEQUAL、不剔除，无纹理状态，缓冲 8192。
     * 目标没有每 draw 写 {@code time} 的通道，旧 GLSL 也不能挂目标管线，故回退为 {@link #SHIELD_PIPELINE}
     * （原版 {@code core/position_color}，顶点色 × ColorModulator）。旧调用方传的是白色 rgb + alpha=显形强度，
     * 因此新行为是<b>白色半透明椭球薄膜</b>：保留几何、混合、深度、不剔除、缓冲 8192、sortOnUpload；丢失紫色调色板、
     * 菲涅尔、晶格、扫波、闪烁与时间动画。顶点格式仍为 POSITION_COLOR_TEX_LIGHTMAP（UV0/UV2 被该着色器忽略）。</p>
     */
    public static final RenderType DARK_SHIELD_FILM = RenderType.create("superbia_dark_shield_film",
            RenderSetup.builder(SHIELD_PIPELINE)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(8192)
                    .sortOnUpload()
                    .createRenderSetup());

    // ------------------------------------------------------------------ 旧 NUKE_SMOKE / NUKE_GLOW

    /**
     * 湮灭弹烟雾层：旧线用原版带纹理的 POSITION_COLOR_TEX_LIGHTMAP 着色器 + {@link #NUKE_SMOKE_TEX}，TRANSLUCENT、
     * 只写颜色不写深度、LEQUAL、不剔除，缓冲 16384。
     *
     * <p>目标无 {@code position_color_tex_lightmap} 核心着色器，回退为 {@link #NUKE_SMOKE_PIPELINE}：原版
     * {@code core/position_tex_color}（贴图×顶点色，无光照/无雾），顶点格式保留 POSITION_COLOR_TEX_LIGHTMAP 以兼容旧
     * 顶点写入（UV2 不再采样，即无 lightmap 明暗；与已迁 {@code NukeClientEffects} 自建管线的无光近似一致）。
     * 混合/深度/剔除、缓冲 16384、sortOnUpload 保留。已迁 {@code NukeClientEffects} 自带私有管线与提交路径，不使用本常量。</p>
     */
    public static final RenderType NUKE_SMOKE = RenderType.create("superbia_nuke_smoke",
            RenderSetup.builder(NUKE_SMOKE_PIPELINE)
                    .withTexture("Sampler0", NUKE_SMOKE_TEX)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(16384)
                    .sortOnUpload()
                    .createRenderSetup());

    /**
     * 湮灭弹辉光层：旧线跑自定义 {@code nuke_fx}（glow=1：2 层值噪声 fbm + 图集自身明暗生成流动等离子丝/丝状侵蚀，
     * 时间由 OutputStateShard 写入）+ {@link #NUKE_GLOW_TEX}，LIGHTNING 加色、只写颜色不写深度、LEQUAL、不剔除，缓冲 16384。
     *
     * <p>目标回退：{@link #NUKE_GLOW_PIPELINE}（原版 {@code core/position_tex_color}）→ 图集静态纹理 × 顶点色后加色混合。
     * 丢失 {@code time}/{@code glow} 驱动的 fbm 噪声、等离子丝流动、hot 提亮与逐帧闪烁；只剩静态辉光图集 + 顶点色。
     * 加色混合、深度/剔除、缓冲 16384、sortOnUpload、顶点格式 POSITION_COLOR_TEX_LIGHTMAP 保留。
     * 已迁 {@code NukeClientEffects} 自带私有管线与提交路径，不使用本常量。</p>
     */
    public static final RenderType NUKE_GLOW = RenderType.create("superbia_nuke_glow",
            RenderSetup.builder(NUKE_GLOW_PIPELINE)
                    .withTexture("Sampler0", NUKE_GLOW_TEX)
                    .setOutputTarget(OutputTarget.MAIN_TARGET)
                    .bufferSize(16384)
                    .sortOnUpload()
                    .createRenderSetup());

    // ------------------------------------------------------------------ 旧 cosmicShell(mask, spriteRect)（球面采样星空）

    /** 一个遮罩对应一个 RenderType 与一个 uniforms 快照；缓存键仍只用 mask（与旧线一致，首个 spriteRect 生效）。 */
    private static final Map<Identifier, RenderType> COSMIC_SHELLS = new HashMap<>();
    private static final Map<Identifier, CosmicUniforms> COSMIC_SHELL_UNIFORMS = new HashMap<>();

    /**
     * 球面采样星空的 RenderType（旧线：方块图集单采样、图集矩形/相机参数在批次 flush 时经 {@code CosmicUniforms} 写进
     * 自定义 {@code cosmic_shell} 程序，程序化 26 层立方体面采样星场 + 每物品遮罩门控）。
     *
     * <p>目标回退：{@link #COSMIC_SHELL_PIPELINE}（原版 {@code core/position_tex_color}）绑定方块图集
     * （{@link #BLOCK_ATLAS}），按顶点 UV 直接采样物品 sprite 并乘顶点色——即把物品贴图再半透明叠一遍；
     * <b>不再产生程序化星空</b>，也不再有遮罩门控、逐帧漂移、yaw/pitch/guiMode 分支。保留旧名
     * {@code superbia_cosmic_shell_<hash>}、缓冲 256、sortOnUpload、TRANSLUCENT、只读深度不写、双面。
     * {@code CosmicUniforms} 仍被创建并保留在 {@link #COSMIC_SHELL_UNIFORMS} 中记录快照，但目标 {@code RenderType.draw}
     * 不提供逐 draw 自定义 uniform 通道，快照不会上传到 GPU（详见 {@link CosmicUniforms}）。</p>
     *
     * <p>注意：目标把物品图集独立为 {@code textures/atlas/items.png}；旧线物品与方块共用方块图集。本类按旧线绑定
     * 方块图集，未来迁 {@code CosmicBakedModel}/{@code CosmicUniforms} 时必须让 sprite 来源与这里绑定的图集一致，
     * 否则会采到错误图集（属未验证接线边界）。</p>
     */
    public static RenderType cosmicShell(Identifier mask, float[] spriteRect) {
        return COSMIC_SHELLS.computeIfAbsent(mask, m -> {
            CosmicUniforms uniforms = new CosmicUniforms(m, spriteRect);
            COSMIC_SHELL_UNIFORMS.put(m, uniforms);
            return RenderType.create(
                    "superbia_cosmic_shell_" + Integer.toHexString(m.hashCode()),
                    RenderSetup.builder(COSMIC_SHELL_PIPELINE)
                            .withTexture("Sampler0", BLOCK_ATLAS)
                            .setOutputTarget(OutputTarget.MAIN_TARGET)
                            .bufferSize(256)
                            .sortOnUpload()
                            .createRenderSetup());
        });
    }

    /** 取某个遮罩对应的 {@link CosmicUniforms} 快照器；未创建过该遮罩的 RenderType 时返回 {@code null}。 */
    static CosmicUniforms cosmicUniforms(Identifier mask) {
        return COSMIC_SHELL_UNIFORMS.get(mask);
    }

    /**
     * 当前是否在正交投影下（物品栏等 GUI）。
     *
     * <p>旧线读 {@code RenderSystem.getProjectionMatrix().m33() > 0.5F}（透视 m33=0、正交 m33=1）。目标
     * {@code RenderSystem.getProjectionMatrix()} 已不返回矩阵，只保留投影矩阵缓冲与显式类型
     * {@link RenderSystem#getProjectionType()}（GUI 渲染在 {@code GuiRenderer}/{@code GuiItemAtlas}/物品栏预览处设为
     * {@link ProjectionType#ORTHOGRAPHIC}，世界渲染设为 {@link ProjectionType#PERSPECTIVE}），因此改为按类型判断。
     * 仍在调用时现算，供未来批次/快照逻辑沿用旧线"不要缓存跨上下文静态布尔"的约定。</p>
     */
    public static boolean isOrthographic() {
        return RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
    }
}
