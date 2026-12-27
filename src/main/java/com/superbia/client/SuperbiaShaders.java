package com.superbia.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/**
 * 物品星空/盔甲/背翼/核爆/护盾着色器槽位（目标 26.1.2 适配版）。
 *
 * <h2>旧 API → 目标 API 映射</h2>
 * <ul>
 *   <li>旧线在本类持有 5 个 {@code net.minecraft.client.renderer.ShaderInstance}，由
 *       {@code onRegisterShaders(RegisterShadersEvent)} 调 {@code event.registerShader(new ShaderInstance(...), setter)}
 *       在着色器资源重载时编译并回填。目标已删除 {@code ShaderInstance}、{@code RegisterShadersEvent} 与
 *       {@code RenderStateShard.ShaderStateShard}；可注册的对象改为不可变的 {@link RenderPipeline}
 *       （{@code RenderPipeline.builder(...).withVertexShader(...).withFragmentShader(...)...build()}）。</li>
 *   <li>因此公开字段 {@code COSMIC_SHELL/COSMIC_ARMOR/WING/NUKE/SHIELD} 保留原字段名与 {@code public static} 修饰，
 *       类型由已移除的 {@code ShaderInstance} 变为 {@link RenderPipeline}。它们是静态构建的不可变管线定义，
 *       类初始化后即非 {@code null}；旧调用方常见的 {@code SuperbiaShaders.XXX == null} 就绪门控在新的生命周期下
 *       恒为"已就绪"（旧线用于防资源加载失败时 NPE；目标原版核心着色器由游戏自身保证存在，惰性编译失败只影响该管线绘制）。</li>
 *   <li>入口方法 {@code onRegisterShaders(RegisterShadersEvent)} 改为
 *       {@link #onRegisterRenderPipelines(RegisterRenderPipelinesEvent)}：目标 NeoForge 在 mod 总线、客户端启动时触发
 *       {@code RegisterRenderPipelinesEvent}，用 {@code event.registerPipeline(...)} 把自定义管线加入
 *       {@code RenderPipelines} 的预编译集合（{@code ShaderManager.apply} 会对静态管线逐一 {@code precompilePipeline}）。
 *       不调用该方法时管线仍会在首次绘制时由 {@code GlDevice.getOrCompilePipeline} 惰性编译。</li>
 * </ul>
 *
 * <h2>为什么字段指向的是"回退管线"而不是随包的旧 GLSL</h2>
 * {@code assets/superbia/shaders/core/{cosmic_shell,cosmic_armor,cosmic,wing,nuke_fx,energy_shield}.{vsh,fsh,json}}
 * 原样保留在工程中，但它们是 {@code #version 150} + 裸矩阵/裸 float/vec4 uniform 的旧格式；目标着色器为
 * {@code #version 330} 并从 {@code layout(std140)} UBO 读取 {@code ModelViewMat/ProjMat/Fog/...}，
 * {@code GlProgram.setupUniforms} 只绑定 UBO 与 sampler，不给裸 float/vec4 任何赋值路径，旧 JSON 也不再被读取。
 * 本次交付不改资源、不新增 {@code #version 330} 着色器文件，所以 5 个字段指向 {@link SuperbiaRenderTypes} 内用原版
 * {@code core/position_tex_color}/{@code core/position_color} 搭出的静态回退管线：名字/入口/预编译流程保留，
 * 旧程序化星空、像素溶解、fbm 等离子、菲涅尔晶格效果<b>没有</b>被等价实现（差异清单见 {@link SuperbiaRenderTypes}）。</p>
 */
public final class SuperbiaShaders {
    /** 旧 {@code cosmic_shell}（球面采样星空）→ 原版无光贴图回退管线，供 {@code cosmicShell(...)} 使用。 */
    public static final RenderPipeline COSMIC_SHELL = SuperbiaRenderTypes.COSMIC_SHELL_PIPELINE;

    /** 旧 {@code cosmic_armor}（盔甲/皮肤/背翼星空与像素格遮罩）→ 原版无光贴图回退管线，供 {@code COSMIC_ARMOR} 与 {@code cosmicArmor(...)} 使用。 */
    public static final RenderPipeline COSMIC_ARMOR = SuperbiaRenderTypes.COSMIC_ARMOR_PIPELINE;

    /**
     * 旧 {@code wing}（背翼底面透光/亮边，带像素溶解）→ 背翼底面主变体的原版无光贴图回退管线。
     * 旧线 {@code wingGlow(...)} 与 {@code wingBase(...)} 共用同一个 GLSL、只换混合/深度写状态；目标一条管线只能带一组
     * 状态，亮边另用 {@link SuperbiaRenderTypes} 内的加色变体 {@code WING_GLOW_PIPELINE}，本字段只指向底面变体。
     */
    public static final RenderPipeline WING = SuperbiaRenderTypes.WING_BASE_PIPELINE;

    /** 旧 {@code nuke_fx}（glow=1 的 fbm 等离子丝/丝状侵蚀，核爆辉光层）→ 原版无光贴图 + LIGHTNING 加色回退管线，供 {@code NUKE_GLOW} 使用。 */
    public static final RenderPipeline NUKE = SuperbiaRenderTypes.NUKE_GLOW_PIPELINE;

    /** 旧 {@code energy_shield}（菲涅尔边缘 + 六边形晶格 + 上行扫波）→ 原版 {@code core/position_color} 顶点色回退管线，供 {@code DARK_SHIELD_FILM} 使用。 */
    public static final RenderPipeline SHIELD = SuperbiaRenderTypes.SHIELD_PIPELINE;

    /** 防止未来接线方把同一个 {@code RegisterRenderPipelinesEvent} 处理重复挂两次时触发目标"重复管线 location"异常。 */
    private static boolean registered;

    private SuperbiaShaders() {
    }

    /**
     * 目标 26 的着色器槽位入口：替代旧 {@code onRegisterShaders(RegisterShadersEvent)}。应在客户端 mod 事件总线
     * （{@code @EventBusSubscriber(value = Dist.CLIENT, modid = Superbia.MODID)} 的静态 {@code @SubscribeEvent} 方法或
     * {@code modEventBus.addListener(...)}）收到 {@link RegisterRenderPipelinesEvent} 时调用一次。
     *
     * <p>只把本类公开的 5 条槽位管线（星空壳、盔甲、背翼底面、核爆辉光、护盾回退）交给目标预编译；
     * 背翼加色变体、核爆烟雾回退、黑洞两条纯顶点色管线未在此登记，由目标在首次使用时惰性编译（它们只用原版核心着色器，
     * 与已迁 {@code NukeClientEffects}/{@code DarkMatterShieldEffect} 的惰性路径相同）。重复调用会被忽略。</p>
     */
    public static void onRegisterRenderPipelines(RegisterRenderPipelinesEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        event.registerPipeline(COSMIC_SHELL);
        event.registerPipeline(COSMIC_ARMOR);
        event.registerPipeline(WING);
        event.registerPipeline(NUKE);
        event.registerPipeline(SHIELD);
    }
}
