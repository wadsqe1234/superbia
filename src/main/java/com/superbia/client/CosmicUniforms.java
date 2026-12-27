package com.superbia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/**
 * 球面采样星空的逐物品 uniform 采样器（目标 26.1.2 适配版）。
 *
 * <h2>旧线语义</h2>
 * 旧 {@code SuperbiaRenderTypes.cosmicShell(mask, spriteRect)} 为每个遮罩创建一个本类实例，挂在
 * {@code RenderStateShard.OutputStateShard} 的 run 回调上：批次 flush、程序绑定之后执行 {@link #run()}，调用
 * {@code ShaderInstance.getUniform(name).set(...)} 写 {@code spriteRect}/{@code maskRect}（vec4）、{@code time}/{@code yaw}/
 * {@code pitch}/{@code opacity}/{@code guiMode}（float）。遮罩 sprite 的图集矩形在第一次执行时解析并缓存（模型烘焙早于图集拼接）。
 *
 * <h2>目标线为什么不能再逐 draw 下发</h2>
 * <ul>
 *   <li>目标已移除 {@code ShaderInstance}、{@code Uniform}、{@code RenderStateShard}/{@code OutputStateShard}，
 *       没有"批次 flush 前执行的回调"挂点；{@code RenderType.create(String, RenderSetup)} 只有声明式状态。</li>
 *   <li>目标 {@code RenderType.draw(MeshData)} 每次立即绘制固定只写 {@code DynamicTransforms}（来自
 *       {@code RenderSystem.getDynamicUniforms().writeTransform(modelView, colorModulator, modelOffset, textureMatrix)}）
 *       并调用 {@code RenderSystem.bindDefaultUniforms} 绑定 {@code Projection}/{@code Fog}/{@code Globals}/{@code Lighting}；
 *       {@code DynamicUniforms} 只公开 {@code writeTransform/writeTransforms/writeChunkSections} 三种固定布局的写入，
 *       没有任意命名的自定义 uniform 槽位，{@code RenderSetup}/{@code RenderType} 也没有可插入的 per-draw 回调。</li>
 *   <li>{@code GlProgram.setupUniforms} 只把管线声明的 {@code UNIFORM_BUFFER}/{@code TEXEL_BUFFER} 块与 sampler 记入
 *       {@code uniformsByName}；旧 {@code cosmic_shell}/{@code cosmic_armor} 等 GLSL 的裸 {@code uniform float time/yaw/pitch/
 *       opacity/guiMode/useMask/glow} 与裸 {@code uniform vec4 spriteRect/maskRect} 不构成 UBO，不在可绑定对象之列；
 *       它们又仍是 {@code #version 150}，没有目标 {@code layout(std140)} 块名可供管线引用。</li>
 * </ul>
 *
 * <h2>目标替代：CPU 侧 uniform 快照</h2>
 * 本类仍实现 {@link Runnable}、保留 {@code (Identifier maskSprite, float[] spriteRect)} 构造签名与 {@link #run()} 入口，
 * 但 {@code run()} 不再写 GPU，而是按旧公式<b>采样并保存</b>同一组 uniform 值：
 * <ul>
 *   <li>{@code spriteRect}：构造时传入（{@code null} → {0,0,1,1}），原样保留；</li>
 *   <li>{@code maskRect}：首次 {@code run()} 时从方块图集解析遮罩 sprite 为 (u0,v0,宽,高) 并缓存。目标取图集路径为
 *       {@code Minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(maskSprite)}
 *       （旧 {@code Minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(maskSprite)} 已移除）；</li>
 *   <li>{@code time}：{@code (System.currentTimeMillis() % 1_000_000L) / 1000.0F}（墙钟秒，约 1000 秒循环）；</li>
 *   <li>{@code yaw}/{@code pitch}：{@code Minecraft.getInstance().gameRenderer.getMainCamera()} 的
 *       {@code yaw()}/{@code xRot()} 角度（旧 {@code getYRot()}/{@code getXRot()} 已改名），gameRenderer 为 null 时保持旧值；</li>
 *   <li>{@code guiMode}：调用时现算 {@code SuperbiaRenderTypes.isOrthographic() ? 1.0F : 0.0F}（目标按
 *       {@code RenderSystem.getProjectionType()} 判断），不缓存跨上下文静态布尔；</li>
 *   <li>{@code opacity}：固定写 1.0F。</li>
 * </ul>
 * 读取方用 {@link #time()}/{@link #yaw()}/{@link #pitch()}/{@link #opacity()}/{@link #guiMode()}/{@link #spriteRect()}/
 * {@link #maskRect()} 取快照。{@link SuperbiaRenderTypes#cosmicShell(Identifier, float[])} 会创建并保存每个遮罩的实例
 * （包内 {@code SuperbiaRenderTypes.cosmicUniforms(mask)} 可取），但当前没有任何挂点会自动调用 {@code run()}；
 * 未来若迁 {@code CosmicBakedModel}，可在提交绘制前调用一次以取得当帧快照。这些值<b>不会</b>影响
 * {@code position_tex_color} 回退管线的输出——旧 {@code cosmic_shell} 的星空/遮罩门控/相机旋转/正交分支均未在 GPU 复原。
 */
public final class CosmicUniforms implements Runnable {
    private final Identifier maskSprite;
    private final float[] spriteRect;
    private final float[] maskRect = new float[4];
    private boolean resolved;

    // ---- 目标 26：原本要写进 ShaderInstance 的 uniform 现在只在本对象内保存为快照 ----
    private float time;
    private float yaw;
    private float pitch;
    private float opacity = 1.0F;
    private float guiMode;

    CosmicUniforms(Identifier maskSprite, float[] spriteRect) {
        this.maskSprite = maskSprite;
        this.spriteRect = spriteRect == null ? new float[]{0.0F, 0.0F, 1.0F, 1.0F} : spriteRect;
    }

    /**
     * 采样一帧 uniform 快照。旧线这是 outputState 的 per-draw 回调；目标没有等价挂点，调用方需自行在合适的渲染线程时机调用。
     * 槽位 {@link SuperbiaShaders#COSMIC_SHELL} 为空（理论上不会，字段为静态非空管线）时保持旧线的直接返回行为。
     */
    @Override
    public void run() {
        if (SuperbiaShaders.COSMIC_SHELL == null) {
            return;
        }
        if (!this.resolved) {
            this.resolveRects();
        }
        this.time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer != null) {
            var camera = mc.gameRenderer.getMainCamera();
            this.yaw = camera.yRot();
            this.pitch = camera.xRot();
        }
        // 与旧线一样在这里现算投影类型：若未来有批次/快照逻辑，不能复用渲染入口缓存的静态布尔。
        this.guiMode = SuperbiaRenderTypes.isOrthographic() ? 1.0F : 0.0F;
        this.opacity = 1.0F;
    }

    /**
     * 从方块图集里取 sprite 矩形（umin, vmin, 宽, 高），只解析一次。
     * 目标 {@code getAtlasOrThrow} 只认图集定义 id（{@link AtlasIds#BLOCKS}），不认纹理路径；{@code getSprite} 对未登记
     * sprite 返回 missing sprite 而不再返回 null，图集未完成拼接时会抛 {@link IllegalStateException}——这里捕获并保持
     * 零矩形（同时置 resolved，遵循旧线"首次使用即定型"的缓存语义）。
     */
    private void resolveRects() {
        this.resolved = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        AtlasManager atlases = mc.getAtlasManager();
        if (atlases == null) {
            return;
        }
        TextureAtlasSprite mask;
        try {
            TextureAtlas lookup = atlases.getAtlasOrThrow(AtlasIds.BLOCKS);
            mask = lookup.getSprite(this.maskSprite);
        } catch (RuntimeException unavailable) {
            return;
        }
        if (mask != null) {
            rectOf(mask, this.maskRect);
        }
    }

    private static void rectOf(TextureAtlasSprite sprite, float[] out) {
        out[0] = sprite.getU0();
        out[1] = sprite.getV0();
        out[2] = sprite.getU1() - sprite.getU0();
        out[3] = sprite.getV1() - sprite.getV0();
    }

    // ------------------------------------------------------------------ 目标新增：只读快照访问器（无 GPU 副作用）

    /** 本采样器对应的遮罩 sprite 标识。 */
    public Identifier maskSprite() {
        return this.maskSprite;
    }

    /** 原样保留的 {@code spriteRect}（umin, vmin, 宽, 高）拷贝。 */
    public float[] spriteRect() {
        return this.spriteRect.clone();
    }

    /** 已解析的遮罩 {@code maskRect}（umin, vmin, 宽, 高）拷贝；未解析成功时为全 0。 */
    public float[] maskRect() {
        return this.maskRect.clone();
    }

    /** 遮罩矩形是否已尝试解析（与旧线 {@code resolved} 同义）。 */
    public boolean isResolved() {
        return this.resolved;
    }

    /** 上次 {@link #run()} 采样的墙钟秒；未调用前为 0。 */
    public float time() {
        return this.time;
    }

    /** 上次 {@link #run()} 采样的相机 yaw（度）；未采样前为 0。 */
    public float yaw() {
        return this.yaw;
    }

    /** 上次 {@link #run()} 采样的相机 pitch（度）；未采样前为 0。 */
    public float pitch() {
        return this.pitch;
    }

    /** 旧线固定写入的 opacity；未调用前也已是 1.0F。 */
    public float opacity() {
        return this.opacity;
    }

    /** 上次 {@link #run()} 采样时是否正交投影（1=物品栏 GUI，0=世界/手持）。 */
    public float guiMode() {
        return this.guiMode;
    }
}
