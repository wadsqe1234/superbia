package com.superbia.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.superbia.Superbia;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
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

    /**
     * 判断当前是否在**正交投影**（GUI）下，并把结果下发给着色器的 {@code guiMode}：
     * 透视矩阵的 m33 = 0，正交矩阵的 m33 = 1。
     *
     * <p>为什么需要它：星空是按视线方向采样的。物品栏里的实体预览用的是正交投影，
     * 所有片元的视线几乎完全平行，整具模型会采样到同一小片天区 ——
     * 表现就是"几乎看不见、只偶尔整体闪一下"。着色器在 {@code guiMode=1} 时
     * 改用模型局部坐标伪造方向，星空才铺得满整个身体。</p>
     */
    private static void setGuiMode(net.minecraft.client.renderer.ShaderInstance shader) {
        var uniform = shader.getUniform("guiMode");
        if (uniform != null) {
            uniform.set(isOrthographic() ? 1.0F : 0.0F);
        }
    }

    /**
     * 当前是否在正交投影下（物品栏等 GUI）。
     *
     * <p>透视投影矩阵 m33 = 0，正交矩阵 m33 = 1。着色器与"用哪套像素格遮罩"都靠它分流。</p>
     */
    public static boolean isOrthographic() {
        return com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix().m33() > 0.5F;
    }

    /**
     * 黑洞核心球体：纯色（POSITION_COLOR）不透明渲染，不需要贴图。
     * 用实体光照会变暗/变亮，这里直接关闭光照影响。
     */
    /** 第一人称手臂 / 皮肤罩层用的星空渲染类型（不采样遮罩，直接整片出星空）。 */
    public static final RenderType COSMIC_ARMOR = RenderType.create(
            "superbia_cosmic_armor_arm",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS,
            256,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.COSMIC_ARMOR))
                    .setTextureState(RenderStateShard.BLOCK_SHEET)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setOutputState(new RenderStateShard.OutputStateShard("superbia_armor_uniforms", () -> {
                        var sh = SuperbiaShaders.COSMIC_ARMOR;
                        if (sh == null) {
                            return;
                        }
                        var t = sh.getUniform("time");
                        if (t != null) {
                            t.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
                        }
                        var mc = net.minecraft.client.Minecraft.getInstance();
                        if (mc.gameRenderer != null) {
                            var cam = mc.gameRenderer.getMainCamera();
                            var yaw = sh.getUniform("yaw");
                            if (yaw != null) {
                                yaw.set(cam.getYRot());
                            }
                            var pitch = sh.getUniform("pitch");
                            if (pitch != null) {
                                pitch.set(cam.getXRot());
                            }
                        }
                        var op = sh.getUniform("opacity");
                        if (op != null) {
                            op.set(1.0F);
                        }
                        setGuiMode(sh);
                        var um = sh.getUniform("useMask");
                        if (um != null) {
                            um.set(0.0F);
                        }
                    }, () -> {}))
                    .createCompositeState(false));

    // ------------------------------------------------------- 盔甲表面特效（共面叠加）
    /**
     * 盔甲星空的**像素格遮罩**（外层：头盔 / 胸甲 / 靴）。
     *
     * <p>着色器 {@code useMask=2} 直接采样绑定贴图的 alpha：遮罩里 alpha=255 的像素才出星点，
     * 其余丢弃。所以"星空只出现在部分像素格"完全由这张 64×32 的图决定，
     * 图案由 {@code tools/pixelgen/gen_armor_star_cells.py} 生成，也可以直接手改 PNG。</p>
     *
     * <p><b>当前生效：{@code accent}（只点亮盔甲的蓝色像素：青色宝石 / 铆钉）。</b></p>
     *
     * <p>两套现成预设（文件名里就是预设名，换预设只改这一行）：</p>
     * <ul>
     *   <li>{@code accent} —— 只点亮青色宝石/铆钉那一小片，layer_1 49 px / layer_2 7 px；
     *       观感是"宝石里藏着星空"（= 项目原有 {@code mask/superbia_layer_x_mask.png} 的设计意图）；</li>
     *   <li>{@code plates} —— 甲板面（青色宝石/铆钉与紫色点缀之外、并向内腐蚀 1 像素），
     *       layer_1 470 px / layer_2 165 px；观感是"盔甲表面浮着星空"（整套铺满，已不是默认）。</li>
     * </ul>
     */
    public static final ResourceLocation STAR_CELLS_OUTER = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_star_cells_accent_1.png");

    /** 盔甲星空的像素格遮罩（内层：护腿）。预设同上，与 {@link #STAR_CELLS_OUTER} 成对切换。 */
    public static final ResourceLocation STAR_CELLS_INNER = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/models/armor/superbia_star_cells_accent_2.png");

    /**
     * **物品栏预览专用**的像素格遮罩（默认与世界上同一套 = {@code accent}）。
     *
     * <p>为什么单独留一组：物品栏是正交投影、且娃娃只有 1 texel ≈ 3 屏幕像素，
     * 蓝色格子只有 1~3 texel（3~9 像素），那个面积里根本放不下"星场"，
     * 无论怎么调都只能是一个亮点。若想在预览里看到铺开的星空，
     * 把这两个常量改成 {@code ..._plates_1.png} / {@code ..._plates_2.png}（甲板面），
     * 世界里的观感不受影响。</p>
     */
    public static final ResourceLocation STAR_CELLS_GUI_OUTER = STAR_CELLS_OUTER;

    /** 物品栏预览专用的像素格遮罩（内层：护腿），与 {@link #STAR_CELLS_GUI_OUTER} 成对切换。 */
    public static final ResourceLocation STAR_CELLS_GUI_INNER = STAR_CELLS_INNER;

    /**
     * 盔甲表面特效的 RenderType：**共面叠加在真实盔甲之上**，不改盔甲材质。
     *
     * <p>按贴图缓存（外层 layer_1 / 内层 layer_2 各一个），由
     * {@link #cosmicArmor(ResourceLocation)} 取用。</p>
     *
     * <p>三个决定成败的状态，缺一个就是上一轮的失败现象：</p>
     * <ol>
     *   <li>{@code LEQUAL_DEPTH_TEST} + 与盔甲**逐像素相同**的几何 → 片元落在同一深度，
     *       允许通过（不做 {@code NO_DEPTH_TEST}：那会让特效透过墙壁与前面的物体画出来）；</li>
     *   <li>{@code VIEW_OFFSET_Z_LAYERING} → 视空间 Z 微缩，把壳朝相机方向压一点点。
     *       这是同类参考实现的关键一步：不依赖"深度值恰好相等"这种浮点巧合，
     *       稳定赢过盔甲本身，也不产生 z-fighting；</li>
     *   <li>{@code COLOR_WRITE}（不写深度）→ 特效不污染后续图层的深度，别人还按盔甲的位置判断遮挡。</li>
     * </ol>
     *
     * <p>贴图状态绑定的是**像素格遮罩**（{@link #STAR_CELLS_OUTER} / {@link #STAR_CELLS_INNER}）：
     * 着色器里 {@code useMask=2} 直接采样 {@code Sampler0} 的 alpha 当遮罩（见 {@code cosmic_armor.fsh}），
     * 于是"只有遮罩选中的像素格才发光"，其余像素按 {@code discard} 丢弃、盔甲原样透出；
     * 被选中的地方 {@code alpha *= 0.45}，盔甲纹路仍然可见。</p>
     */
    private static final Map<ResourceLocation, RenderType> COSMIC_ARMOR_SURFACES = new HashMap<>();

    public static RenderType cosmicArmor(ResourceLocation armorTexture) {
        return COSMIC_ARMOR_SURFACES.computeIfAbsent(armorTexture,
                tex -> createCosmicArmor(tex, 1.0F, "superbia_cosmic_armor_"));
    }

    /**
     * 坐骑护甲（马铠 / 狼铠）专用的星幕叠加层强度。
     *
     * <p>旧版对坐骑护甲与玩家盔甲使用同一档满强度：星空着色器自带的深蓝底幕 + 星点
     * 以 1.0 不透明度整片盖在披挂贴图上，导致底图（基岩斑驳 / 皮革鞍具 / 墨蓝青辉 / 金饰）
     * 在游戏里几乎看不出来。这里把坐骑护甲专用档降到 0.35：深蓝底幕只剩约 3% 的
     * 存在感，星点也只做轻微闪烁，底图始终清晰可见。玩家盔甲的星空不受影响（仍为 1.0）。</p>
     */
    private static final float ANIMAL_ARMOR_STAR_OPACITY = 0.35F;

    /** 坐骑护甲用的柔化星幕 RenderType 缓存（与玩家盔甲的 {@link #COSMIC_ARMOR_SURFACES} 分开）。 */
    private static final Map<ResourceLocation, RenderType> COSMIC_ARMOR_SOFT_SURFACES = new HashMap<>();

    /**
     * 坐骑护甲柔化版星幕：与 {@link #cosmicArmor(ResourceLocation)} 同一套着色器与遮罩
     * （绑定披挂贴图、用其 alpha 当遮罩），仅把整体不透明度降到
     * {@link #ANIMAL_ARMOR_STAR_OPACITY}，让披挂贴图本身清晰可读，只叠一层很淡的星点。
     */
    public static RenderType cosmicArmorSurface(ResourceLocation armorTexture) {
        return COSMIC_ARMOR_SOFT_SURFACES.computeIfAbsent(armorTexture,
                tex -> createCosmicArmor(tex, ANIMAL_ARMOR_STAR_OPACITY, "superbia_cosmic_armor_surface_"));
    }

    private static RenderType createCosmicArmor(ResourceLocation tex, float opacity, String namePrefix) {
        return RenderType.create(
                namePrefix + Integer.toHexString(tex.hashCode()),
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.COSMIC_ARMOR))
                        // 直接绑定盔甲贴图（盔甲贴图是独立文件，不走图集），着色器拿它的 alpha 当遮罩
                        .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        // ★ 共面叠加的胜负手：视空间 Z 微缩（参考实现同样用这一手）
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .setOutputState(new RenderStateShard.OutputStateShard(
                                namePrefix + "uniforms_" + Integer.toHexString(tex.hashCode()), () -> {
                            var sh = SuperbiaShaders.COSMIC_ARMOR;
                            if (sh == null) {
                                return;
                            }
                            var t = sh.getUniform("time");
                            if (t != null) {
                                t.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
                            }
                            var mc = net.minecraft.client.Minecraft.getInstance();
                            if (mc.gameRenderer != null) {
                                var cam = mc.gameRenderer.getMainCamera();
                                var yaw = sh.getUniform("yaw");
                                if (yaw != null) {
                                    yaw.set(cam.getYRot());
                                }
                                var pitch = sh.getUniform("pitch");
                                if (pitch != null) {
                                    pitch.set(cam.getXRot());
                                }
                            }
                            var op = sh.getUniform("opacity");
                            if (op != null) {
                                op.set(opacity);
                            }
                            // 2 = 只有绑定贴图（盔甲材质）有像素的地方才发光
                            setGuiMode(sh);
                            var um = sh.getUniform("useMask");
                            if (um != null) {
                                um.set(2.0F);
                            }
                        }, () -> {}))
                        .createCompositeState(false));
    }

    // ------------------------------------------------------- 背翼亮边（加色脉冲）
    private static final Map<ResourceLocation, RenderType> WING_GLOWS = new HashMap<>();

    /** 背翼亮边层：加色混合（LIGHTNING_TRANSPARENCY），不写深度。 */
    public static RenderType wingGlow(ResourceLocation glowTexture) {
        return WING_GLOWS.computeIfAbsent(glowTexture, tex -> RenderType.create(
                "superbia_wing_glow_" + Integer.toHexString(tex.hashCode()),
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.WING))
                        .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                        .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false)));
    }

    private static final Map<ResourceLocation, RenderType> WING_BASES = new HashMap<>();

    /** 背翼底面：半透明翼形遮罩（顶点 alpha 控制淡入淡出），写深度，双面可见。 */
    public static RenderType wingBase(ResourceLocation maskTexture) {
        return WING_BASES.computeIfAbsent(maskTexture, tex -> RenderType.create(
                "superbia_wing_base_" + Integer.toHexString(tex.hashCode()),
                DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.WING))
                        .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                        .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false)));
    }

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

    /**
     * 暗物质能量护盾薄膜：暗紫色半透明椭球外壳。
     * 顶点色（含 alpha）直接来自 {@link DarkMatterShieldEffect} 的渐变；不写深度、不剔除，
     * 这样薄膜既能罩在玩家模型外侧，也能从内外两侧正常看到。
     */
    public static final RenderType DARK_SHIELD_FILM = RenderType.create(
            "superbia_dark_shield_film",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
            VertexFormat.Mode.QUADS,
            8192,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.SHIELD))
                    .setOutputState(new RenderStateShard.OutputStateShard("superbia_energy_shield_uniforms", () -> {
                        var sh = SuperbiaShaders.SHIELD;
                        if (sh == null) return;
                        var t = sh.getUniform("time");
                        if (t != null) t.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
                    }, () -> {}))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

    // ------------------------------------------------------------------ 湮灭弹新特效（方案A：贴图化柔光公告板）
    /** 烟雾/星云图集：256×256，4×4 张 64×64 柔和噪声烟团（程序化原创，tools/pixelbake/gen_nuke_fx.py）。 */
    public static final ResourceLocation NUKE_SMOKE_TEX = ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_smoke.png");
    /** 等离子辉光图集：白炽核心 + 日冕环 + 丝状射线。 */
    public static final ResourceLocation NUKE_GLOW_TEX = ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "textures/entity/nuke_glow.png");

    /** 烟雾层：原版带纹理 shader（零噪声计算，纯图集软烟团 + 顶点色），过绘面积最大所以不用自定义 shader。 */
    public static final RenderType NUKE_SMOKE = RenderType.create("superbia_nuke_smoke",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 16384, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_TEX_LIGHTMAP_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(NUKE_SMOKE_TEX, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

    /** 辉光层：自定义 nuke_fx shader（2 层值噪声的流动等离子丝），加色混合。 */
    public static final RenderType NUKE_GLOW = RenderType.create("superbia_nuke_glow",
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 16384, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.NUKE))
                    .setTextureState(new RenderStateShard.TextureStateShard(NUKE_GLOW_TEX, false, false))
                    .setOutputState(new RenderStateShard.OutputStateShard("superbia_nuke_glow_uniforms", () -> {
                        var sh = SuperbiaShaders.NUKE;
                        if (sh == null) return;
                        var t = sh.getUniform("time");
                        if (t != null) t.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
                        var g = sh.getUniform("glow");
                        if (g != null) g.set(1.0F);
                    }, () -> {}))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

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

    // ------------------------------------------------------ 本源核心：群星万象覆层
    /** 本源核心专用覆层 RenderType 缓存（按遮罩区分）。 */
    private static final Map<ResourceLocation, RenderType> CELESTIAL_SHELLS = new HashMap<>();

    /**
     * 本源核心的“群星万象”覆层 RenderType。
     *
     * <p>与 {@link #cosmicShell(ResourceLocation, float[])} 完全同一套实现原理：同一张方块图集
     * 同时取样遮罩、同一组 {@code spriteRect}/{@code maskRect}/{@code time}/{@code guiMode}
     * uniform、同样的半透明叠加与 {@code outputState} 下发时机、同一批与底图完全重合的覆层四边面。
     * 唯一区别是着色器换成 {@link SuperbiaShaders#ORIGIN_CELESTIAL}：图案从“球面采样小星点”
     * 换成不同颜色的恒星 + 两枚带吸积盘与光子环的黑洞。</p>
     */
    public static RenderType celestialShell(ResourceLocation mask, float[] spriteRect) {
        return CELESTIAL_SHELLS.computeIfAbsent(mask, m -> {
            CosmicUniforms uniforms = new CosmicUniforms(m, spriteRect, () -> SuperbiaShaders.ORIGIN_CELESTIAL);
            return RenderType.create(
                    "superbia_origin_celestial_" + Integer.toHexString(m.hashCode()),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(() -> SuperbiaShaders.ORIGIN_CELESTIAL))
                            // 单采样器：掩膜 sprite 在方块图集里（与 cosmic_shell 相同）
                            .setTextureState(RenderStateShard.BLOCK_SHEET)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                            .setOutputState(new RenderStateShard.OutputStateShard(
                                    "superbia_origin_celestial_uniforms", uniforms, () -> {}))
                            .createCompositeState(false));
        });
    }
}
