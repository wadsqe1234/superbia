package com.superbia.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.superbia.Superbia;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.slf4j.Logger;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Superbia 自定义着色器管线（目标 26.1.2 / NeoForge 26.1.2.130）。
 *
 * <h2>旧 API → 目标 API</h2>
 * <ul>
 *   <li>旧线在 {@code RegisterShadersEvent} 里用 {@code new ShaderInstance(resourceProvider, "superbia:cosmic_shell", ...)}
 *       注册 5 个 GLSL 程序（{@code cosmic_shell / cosmic_armor / wing / nuke_fx / energy_shield}），由
 *       {@code RenderType.CompositeState.setShaderState(ShaderStateShard)} 引用。目标已删除 {@code ShaderInstance} /
 *       {@code RegisterShadersEvent} / {@code ShaderStateShard}；改为在 mod 总线的 {@link RegisterRenderPipelinesEvent}
 *       里用 {@link RenderPipeline.Builder} 注册不可变管线，{@code RenderSetup.builder(pipeline)} 构造 RenderType。</li>
 *   <li>着色器源码从裸 uniform（{@code uniform mat4 ModelViewMat} 等）改为 {@code #version 330} + {@code #moj_import}
 *       引入原版 UBO（{@code minecraft:dynamictransforms.glsl} / {@code minecraft:projection.glsl}），
 *       自定义参数走本模组自己的 std140 UBO {@code SuperbiaParams}（见 {@link SuperbiaShaderUniforms}）。</li>
 * </ul>
 *
 * <h2>管线清单（均基于 DynamicTransforms/Projection/Fog/Lighting 原版 UBO 片段，只声明着色器真正采样的 sampler）</h2>
 * <table>
 *   <tr><th>字段</th><th>着色器</th><th>顶点格式</th><th>混合 / 深度</th><th>用途</th></tr>
 *   <tr><td>{@link #COSMIC_SHELL}</td><td>core/cosmic_shell</td><td>ENTITY</td><td>TRANSLUCENT / LEQUAL 不写深度</td><td>物品星空覆层</td></tr>
 *   <tr><td>{@link #ORIGIN_CELESTIAL}</td><td>core/origin_celestial</td><td>ENTITY</td><td>TRANSLUCENT / LEQUAL 不写深度</td><td>本源核心“群星万象”覆层</td></tr>
 *   <tr><td>{@link #COSMIC_ARMOR}</td><td>core/cosmic_armor</td><td>ENTITY</td><td>TRANSLUCENT / LEQUAL 不写深度</td><td>皮肤罩层、盔甲表面星空、背翼星空、第一人称手臂</td></tr>
 *   <tr><td>{@link #WING_BASE}</td><td>core/wing</td><td>ENTITY</td><td>TRANSLUCENT / LEQUAL 写深度</td><td>背翼底面（旧 COLOR_DEPTH_WRITE）</td></tr>
 *   <tr><td>{@link #WING_GLOW}</td><td>core/wing</td><td>ENTITY</td><td>LIGHTNING(加色) / LEQUAL 不写深度</td><td>背翼亮边（旧 LIGHTNING_TRANSPARENCY）</td></tr>
 *   <tr><td>{@link #NUKE_GLOW}</td><td>core/nuke_fx</td><td>POSITION_COLOR_TEX_LIGHTMAP</td><td>LIGHTNING(加色) / LEQUAL 不写深度</td><td>湮灭弹辉光（glow=1 的 fbm 等离子丝）</td></tr>
 *   <tr><td>{@link #SHIELD}</td><td>core/energy_shield</td><td>POSITION_COLOR_TEX_LIGHTMAP</td><td>TRANSLUCENT / LEQUAL 不写深度</td><td>暗物质能量护盾薄膜</td></tr>
 * </table>
 *
 * <p>字段在 {@link #onRegisterRenderPipelines(RegisterRenderPipelinesEvent)} 里赋值（仅客户端启动期一次），
 * 之前为 {@code null}；所有引用方（{@link SuperbiaRenderTypes} 的惰性 RenderType 工厂）都在首次绘制时读取，不缓存跨注册期的空值。</p>
 */
public final class SuperbiaShaders {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** 渲染管线 location 与着色器资源路径的命名空间。 */
    public static final String NS = Superbia.MODID;

    /** 物品星空覆层（cosmic_shell 着色器）。 */
    public static RenderPipeline COSMIC_SHELL;

    /** 本源核心专属“群星万象”覆层（origin_celestial 着色器）。 */
    public static RenderPipeline ORIGIN_CELESTIAL;

    /** 盔甲 / 皮肤罩 / 背翼星空 / 第一人称手臂（cosmic_armor 着色器）。 */
    public static RenderPipeline COSMIC_ARMOR;

    /** 背翼底面：wing 着色器 + TRANSLUCENT、写深度。 */
    public static RenderPipeline WING_BASE;

    /** 背翼亮边：wing 着色器 + LIGHTNING 加色、不写深度。 */
    public static RenderPipeline WING_GLOW;

    /** 湮灭弹辉光：nuke_fx 着色器 + LIGHTNING 加色、不写深度。 */
    public static RenderPipeline NUKE_GLOW;

    /** 暗物质能量护盾薄膜：energy_shield 着色器 + TRANSLUCENT、不写深度。 */
    public static RenderPipeline SHIELD;

    /** 旧线“LEQUAL 深度测试、不写深度”（COLOR_WRITE + LEQUAL_DEPTH_TEST）。 */
    private static final DepthStencilState LEQUAL_NO_DEPTH_WRITE = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false);

    /** 旧线“LEQUAL 深度测试、写深度”（COLOR_DEPTH_WRITE + LEQUAL_DEPTH_TEST）。 */
    private static final DepthStencilState LEQUAL_DEPTH_WRITE = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true);

    private static boolean registered;

    private SuperbiaShaders() {
    }

    /**
     * 客户端 mod 总线入口（由 {@link SuperbiaClient#onRegisterRenderPipelines} 调用）。
     * 只执行一次；重复调用（例如其它接线方也挂了同一事件）会被忽略，避免目标 “duplicate pipeline location” 异常。
     */
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        registerIsolated(event, "cosmic_shell", () -> effectPipeline("cosmic_shell", "cosmic_shell",
                DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, LEQUAL_NO_DEPTH_WRITE, true, true),
                pipeline -> COSMIC_SHELL = pipeline);
        registerIsolated(event, "origin_celestial", () -> effectPipeline("origin_celestial", "origin_celestial",
                DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, LEQUAL_NO_DEPTH_WRITE, true, true),
                pipeline -> ORIGIN_CELESTIAL = pipeline);
        registerIsolated(event, "cosmic_armor", () -> effectPipeline("cosmic_armor", "cosmic_armor",
                DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, LEQUAL_NO_DEPTH_WRITE, true, true),
                pipeline -> COSMIC_ARMOR = pipeline);
        registerIsolated(event, "wing_base", () -> effectPipeline("wing_base", "wing",
                DefaultVertexFormat.ENTITY, BlendFunction.TRANSLUCENT, LEQUAL_DEPTH_WRITE, false, true),
                pipeline -> WING_BASE = pipeline);
        registerIsolated(event, "wing_glow", () -> effectPipeline("wing_glow", "wing",
                DefaultVertexFormat.ENTITY, BlendFunction.LIGHTNING, LEQUAL_NO_DEPTH_WRITE, false, true),
                pipeline -> WING_GLOW = pipeline);
        registerIsolated(event, "nuke_glow", () -> effectPipeline("nuke_glow", "nuke_fx",
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, BlendFunction.LIGHTNING, LEQUAL_NO_DEPTH_WRITE, true, true),
                pipeline -> NUKE_GLOW = pipeline);
        registerIsolated(event, "energy_shield", () -> effectPipeline("energy_shield", "energy_shield",
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, BlendFunction.TRANSLUCENT, LEQUAL_NO_DEPTH_WRITE, true, false),
                pipeline -> SHIELD = pipeline);
    }

    /**
     * 每条管线独立构造并注册：某一条着色器/管线注册失败时只记录错误，不阻断后续管线
     * （尤其是本源核心专门着色器失败时，WING / NUKE / SHIELD 等既有特效仍须正常注册）。
     */
    private static void registerIsolated(RegisterRenderPipelinesEvent event, String name,
                                         Supplier<RenderPipeline> factory, Consumer<RenderPipeline> sink) {
        try {
            sink.accept(register(event, factory.get()));
        } catch (RuntimeException e) {
            LOGGER.error("[superbia] failed to register render pipeline {}", name, e);
        }
    }

    private static RenderPipeline register(RegisterRenderPipelinesEvent event, RenderPipeline pipeline) {
        event.registerPipeline(pipeline);
        return pipeline;
    }

    /**
     * 构造一条自定义着色器管线：原版 UBO 片段（DynamicTransforms / Projection / Fog / Lighting）+ 本模组 .vsh/.fsh，
     * 再指定顶点格式、混合与深度状态；不剔除背面。
     *
     * @param name         管线 location 的 path（{@code superbia:pipeline/<name>}），也用于 RenderType 名称
     * @param shader       {@code superbia:core/<shader>} 的 .vsh/.fsh 基名
     * @param formats      顶点格式（ENTITY 或 POSITION_COLOR_TEX_LIGHTMAP）
     * @param blend        混合函数（TRANSLUCENT = SRC_ALPHA/1-SRC_ALPHA，LIGHTNING = SRC_ALPHA/ONE）
     * @param depth        深度状态（LEQUAL 测试，写或不写深度）
     * @param useUniforms  是否声明并绑定 {@code SuperbiaParams} UBO（用自定义参数的着色器为 true；wing 为 false）
     * @param sampler0     着色器是否采样 {@code Sampler0}（cosmic_shell/cosmic_armor/wing/nuke_fx 为 true；energy_shield 为 false）。
     *                     只声明着色器真正使用的 sampler，避免目标 {@code GlProgram} 的 “does not use sampler” 告警。
     */
    private static RenderPipeline effectPipeline(String name, String shader, VertexFormat formats,
                                                 BlendFunction blend, DepthStencilState depth,
                                                 boolean useUniforms, boolean sampler0) {
        RenderPipeline.Builder builder = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath(NS, "pipeline/" + name))
                .withVertexShader(Identifier.fromNamespaceAndPath(NS, "core/" + shader))
                .withFragmentShader(Identifier.fromNamespaceAndPath(NS, "core/" + shader))
                .withVertexFormat(formats, VertexFormat.Mode.QUADS)
                .withColorTargetState(new ColorTargetState(blend))
                .withDepthStencilState(depth)
                .withCull(false);
        if (sampler0) {
            builder.withSampler("Sampler0");
        }
        if (useUniforms) {
            builder.withUniform(SuperbiaShaderUniforms.UNIFORM_NAME, UniformType.UNIFORM_BUFFER);
        }
        return builder.build();
    }
}
