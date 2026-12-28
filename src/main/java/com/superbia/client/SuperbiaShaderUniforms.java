package com.superbia.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * 目标 26.1.2 的自定义着色器参数下发器（UBO 切片版）。
 *
 * <h2>为什么需要它</h2>
 * <p>1.21.1 时代，自定义 {@code ShaderInstance} 的 {@code time/yaw/pitch/opacity/guiMode/useMask/glow/spriteRect/maskRect}
 * 都是普通 uniform，挂在 {@code RenderStateShard.OutputStateShard} 上、批次 flush 时逐个 {@code Uniform.set(...)}。
 * 目标 26.1.2 没有这些 API：{@code GlProgram} 只为 {@code layout(std140)} UBO 与 sampler 绑定数据，普通 uniform 没有赋值通道，
 * {@code RenderType} 也不再提供逐 draw 的回调。可用的通道只有一条：{@code RenderType.draw(MeshData)} 先
 * {@code renderPass.setPipeline(pipeline)}，再 {@code RenderSystem.bindDefaultUniforms(renderPass)}，然后绘制。</p>
 *
 * <h2>做法（与 Re-Avaritia 26.1.2 参考实现同构）</h2>
 * <ol>
 *   <li>三条客户端 Mixin（{@code SuperbiaRenderPassMixin}/{@code SuperbiaRenderTypeMixin}/{@code SuperbiaRenderSystemMixin}）
 *       把“当前管线 / 当前正在 draw 的 RenderType / 每帧结束”三个时机转发进来；</li>
 *   <li>提交阶段调用 {@link #set(RenderType, Effect, ...)}：把该 RenderType（或该管线族）本次要用的参数写进
 *       {@link DynamicUniformStorage} 的一块切片，并记下 RenderType → 切片；</li>
 *   <li>真正的 draw 发生时，{@code bindDefaultUniforms} 的 TAIL 注入调用 {@link #bindIfSuperbia(RenderPass)}：
 *       按当前管线身份认出本模组的着色器族，取当前 RenderType 对应的切片（没有则退回落最近一次该族的写入），
 *       用 {@code renderPass.setUniform("SuperbiaParams", slice)} 绑定到管线的 UBO。</li>
 * </ol>
 *
 * <h2>UBO 布局（std140，4 × vec4 = 64 字节，与 {@code SuperbiaParams} 块一致）</h2>
 * <pre>
 *   Params0   = (time, yaw, pitch, opacity)
 *   Params1   = (guiMode, useMask, glow, reserved)
 *   SpriteRect= (u0, v0, du, dv)   —— 物品 sprite 在 items 图集中的矩形（cosmic_shell）
 *   MaskRect  = (u0, v0, du, dv)   —— 遮罩 sprite 在方块图集中的矩形（cosmic_shell / cosmic_armor useMask=1）
 * </pre>
 * 各自定义着色器（除不使用自定义参数的 wing 外）声明同一个块（只读取自己需要的字段），因此共用一套切片类型与 {@link Effect} 分类。
 * 背翼的 {@code wing} 着色器不需要任何自定义参数，不声明该 UBO，也不在本类的 {@link Effect} 里。
 */
public final class SuperbiaShaderUniforms {
    /** GLSL 里的 uniform block 名，必须与各 .fsh 中的 {@code layout(std140) uniform SuperbiaParams} 一致。 */
    public static final String UNIFORM_NAME = "SuperbiaParams";
    /** 4 × vec4 = 64 字节。 */
    private static final int UBO_SIZE = 64;
    private static final int INITIAL_CAPACITY = 32;

    private static final Map<Effect, GpuBufferSlice> CURRENT_SLICES = new EnumMap<>(Effect.class);
    private static final Map<RenderType, GpuBufferSlice> RENDER_TYPE_SLICES = new IdentityHashMap<>();
    @Nullable
    private static DynamicUniformStorage<ParamsUniform> storage;
    @Nullable
    private static RenderPipeline activePipeline;
    @Nullable
    private static RenderType activeRenderType;

    private SuperbiaShaderUniforms() {
    }

    /** 着色器族：按管线身份区分，决定回退切片用哪一份“最近一次写入”。 */
    public enum Effect {
        COSMIC_SHELL,
        ORIGIN_CELESTIAL,
        COSMIC_ARMOR,
        NUKE,
        SHIELD;

        @Nullable
        static Effect fromPipeline(@Nullable RenderPipeline pipeline) {
            if (pipeline == null) {
                return null;
            }
            if (pipeline == SuperbiaShaders.COSMIC_SHELL) {
                return COSMIC_SHELL;
            }
            if (pipeline == SuperbiaShaders.ORIGIN_CELESTIAL) {
                return ORIGIN_CELESTIAL;
            }
            if (pipeline == SuperbiaShaders.COSMIC_ARMOR) {
                return COSMIC_ARMOR;
            }
            if (pipeline == SuperbiaShaders.NUKE_GLOW) {
                return NUKE;
            }
            if (pipeline == SuperbiaShaders.SHIELD) {
                return SHIELD;
            }
            return null;
        }
    }

    /**
     * 只按着色器族记录参数（不绑定具体 RenderType）。用于同一帧内该族所有 draw 共用同一组参数的情形。
     */
    public static void set(Effect effect, float time, float yaw, float pitch, float opacity,
                           float guiMode, float useMask, float glow,
                           @Nullable float[] spriteRect, @Nullable float[] maskRect) {
        CURRENT_SLICES.put(effect, write(time, yaw, pitch, opacity, guiMode, useMask, glow, spriteRect, maskRect));
    }

    /**
     * 按 RenderType 记录参数：该 RenderType 的 draw 会用这一份切片。这是逐物品/逐遮罩渲染的主要入口。
     */
    public static void set(RenderType renderType, Effect effect, float time, float yaw, float pitch, float opacity,
                           float guiMode, float useMask, float glow,
                           @Nullable float[] spriteRect, @Nullable float[] maskRect) {
        GpuBufferSlice slice = write(time, yaw, pitch, opacity, guiMode, useMask, glow, spriteRect, maskRect);
        CURRENT_SLICES.put(effect, slice);
        RENDER_TYPE_SLICES.put(renderType, slice);
    }

    private static GpuBufferSlice write(float time, float yaw, float pitch, float opacity,
                                        float guiMode, float useMask, float glow,
                                        @Nullable float[] spriteRect, @Nullable float[] maskRect) {
        return storage().writeUniform(new ParamsUniform(
                time, yaw, pitch, opacity, guiMode, useMask, glow, 0.0F,
                rect(spriteRect, 0), rect(spriteRect, 1), rect(spriteRect, 2), rect(spriteRect, 3),
                rect(maskRect, 0), rect(maskRect, 1), rect(maskRect, 2), rect(maskRect, 3)));
    }

    private static float rect(@Nullable float[] r, int i) {
        return r != null && i < r.length ? r[i] : 0.0F;
    }

    // ------------------------------------------------------------------ 参数取值助手（与旧线 OutputStateShard 的表达式一致）

    /** 旧线的墙钟时间：{@code (System.currentTimeMillis() % 1_000_000L) / 1000.0F}（约 1000 秒一循环的秒数）。 */
    public static float wallTimeSeconds() {
        return (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
    }

    /** 主相机 yaw（度）；相机尚未创建时返回 0。旧线写的是 {@code camera.getYRot()}，目标 {@code Camera} 的方法名为 {@code yRot()}。 */
    public static float cameraYaw() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) {
            return 0.0F;
        }
        var camera = mc.gameRenderer.getMainCamera();
        return camera == null ? 0.0F : camera.yRot();
    }

    /** 主相机 pitch（度）；相机尚未创建时返回 0。 */
    public static float cameraPitch() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) {
            return 0.0F;
        }
        var camera = mc.gameRenderer.getMainCamera();
        return camera == null ? 0.0F : camera.xRot();
    }

    /** guiMode：正交投影（GUI）为 1，否则 0（旧线 {@code RenderSystem.getProjectionMatrix().m33() > 0.5F}）。 */
    public static float guiMode() {
        return SuperbiaRenderTypes.isOrthographic() ? 1.0F : 0.0F;
    }

    private static DynamicUniformStorage<ParamsUniform> storage() {
        if (storage == null) {
            storage = new DynamicUniformStorage<>("Superbia shader uniforms", UBO_SIZE, INITIAL_CAPACITY);
        }
        return storage;
    }

    // ------------------------------------------------------------------ Mixin 转发入口

    public static void setActivePipeline(RenderPipeline pipeline) {
        activePipeline = pipeline;
    }

    public static void setActiveRenderType(RenderType renderType) {
        activeRenderType = renderType;
    }

    public static void clearActiveRenderType(RenderType renderType) {
        if (activeRenderType == renderType) {
            activeRenderType = null;
        }
    }

    /** 由 {@code RenderSystem.bindDefaultUniforms} 的 TAIL 注入调用：给本模组着色器绑定本次 draw 的 UBO 切片。 */
    public static void bindIfSuperbia(RenderPass renderPass) {
        Effect effect = Effect.fromPipeline(activePipeline);
        if (effect == null) {
            return;
        }
        GpuBufferSlice slice = activeRenderType != null ? RENDER_TYPE_SLICES.get(activeRenderType) : null;
        if (slice == null) {
            slice = CURRENT_SLICES.get(effect);
        }
        if (slice != null) {
            renderPass.setUniform(UNIFORM_NAME, slice);
        }
    }

    /** 由 {@code RenderSystem.flipFrame} 的 TAIL 注入调用：一帧结束后清空切片映射并轮转环形缓冲。 */
    public static void endFrame() {
        CURRENT_SLICES.clear();
        RENDER_TYPE_SLICES.clear();
        activePipeline = null;
        activeRenderType = null;
        if (storage != null) {
            storage.endFrame();
        }
    }

    /**
     * std140 数据：16 个 float（64 字节）。全部用标量字段而非数组，使 record 的 equals 按值比较，
     * {@link DynamicUniformStorage#writeUniform} 的相邻去重（lastUniform.equals）才能命中，避免每帧无谓扩容。
     */
    private record ParamsUniform(
            float time, float yaw, float pitch, float opacity,
            float guiMode, float useMask, float glow, float reserved,
            float spriteU, float spriteV, float spriteDu, float spriteDv,
            float maskU, float maskV, float maskDu, float maskDv) implements DynamicUniform {

        @Override
        public void write(ByteBuffer buffer) {
            // Params0
            buffer.putFloat(this.time);
            buffer.putFloat(this.yaw);
            buffer.putFloat(this.pitch);
            buffer.putFloat(this.opacity);
            // Params1
            buffer.putFloat(this.guiMode);
            buffer.putFloat(this.useMask);
            buffer.putFloat(this.glow);
            buffer.putFloat(this.reserved);
            // SpriteRect
            buffer.putFloat(this.spriteU);
            buffer.putFloat(this.spriteV);
            buffer.putFloat(this.spriteDu);
            buffer.putFloat(this.spriteDv);
            // MaskRect
            buffer.putFloat(this.maskU);
            buffer.putFloat(this.maskV);
            buffer.putFloat(this.maskDu);
            buffer.putFloat(this.maskDv);
        }
    }
}
