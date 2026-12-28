package com.superbia.client;

import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * 球面采样星空的 per-item uniform 下发器（挂在 RenderType 的 outputState 上）。
 *
 * <p>为什么用 outputState：原版 {@code RenderType.CompositeState} 的 state 顺序是
 * texture → shader → … → output → …，outputState 在 shaderState 之后执行，
 * 也就是 {@code RenderSystem.setShader} 已经让我们的 program 生效，
 * 这时调用 {@code Uniform.set} 才会写进正确的 program。</p>
 *
 * <p>图集矩形在第一次绘制时解析并缓存（模型烘焙早于图集拼接，烘焙期拿不到 sprite）。</p>
 */
public final class CosmicUniforms implements Runnable {
    private final ResourceLocation maskSprite;
    private final float[] spriteRect;
    private final float[] maskRect = new float[4];
    private final Supplier<ShaderInstance> shaderSupplier;
    private boolean resolved;

    CosmicUniforms(ResourceLocation maskSprite, float[] spriteRect) {
        this(maskSprite, spriteRect, () -> SuperbiaShaders.COSMIC_SHELL);
    }

    CosmicUniforms(ResourceLocation maskSprite, float[] spriteRect, Supplier<ShaderInstance> shaderSupplier) {
        this.maskSprite = maskSprite;
        this.spriteRect = spriteRect == null ? new float[]{0.0F, 0.0F, 1.0F, 1.0F} : spriteRect;
        this.shaderSupplier = shaderSupplier;
    }

    @Override
    public void run() {
        ShaderInstance shader = this.shaderSupplier.get();
        if (shader == null) {
            return;
        }
        if (!this.resolved) {
            this.resolveRects();
        }
        set(shader, "spriteRect", this.spriteRect);
        set(shader, "maskRect", this.maskRect);

        Uniform time = shader.getUniform("time");
        if (time != null) {
            time.set((System.currentTimeMillis() % 1_000_000L) / 1000.0F);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer != null) {
            var camera = mc.gameRenderer.getMainCamera();
            Uniform yaw = shader.getUniform("yaw");
            if (yaw != null) {
                yaw.set(camera.getYRot());
            }
            Uniform pitch = shader.getUniform("pitch");
            if (pitch != null) {
                pitch.set(camera.getXRot());
            }
        }
        // 必须**在这里现算**投影类型：outputState 是批次 flush 时才跑的，
        // 若用渲染入口写下的静态布尔，两种上下文的批次交叉 flush 时就会串值。
        Uniform gui = shader.getUniform("guiMode");
        if (gui != null) {
            gui.set(SuperbiaRenderTypes.isOrthographic() ? 1.0F : 0.0F);
        }
        Uniform opacity = shader.getUniform("opacity");
        if (opacity != null) {
            opacity.set(1.0F);
        }
    }

    /** 从方块图集里取 sprite 矩形（umin, vmin, 宽, 高）。 */
    private void resolveRects() {
        this.resolved = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        var lookup = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite mask = lookup.apply(this.maskSprite);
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

    private static void set(ShaderInstance shader, String name, float[] value) {
        Uniform uniform = shader.getUniform(name);
        if (uniform != null) {
            uniform.set(value[0], value[1], value[2], value[3]);
        }
    }
}
