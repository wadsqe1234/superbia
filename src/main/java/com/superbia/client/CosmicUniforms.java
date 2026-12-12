package com.superbia.client;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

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
    private static final Logger LOGGER = LogUtils.getLogger();

    /** 当前是否在 GUI（正交投影）上下文绘制，由渲染入口设置。 */
    public static volatile float guiMode;

    /** 10 张星芒母题在图集里的 sprite id。 */
    private static final ResourceLocation[] MOTIF_SPRITES = new ResourceLocation[10];

    static {
        for (int i = 0; i < MOTIF_SPRITES.length; i++) {
            MOTIF_SPRITES[i] = ResourceLocation.fromNamespaceAndPath("superbia",
                    "misc/cosmic/superbia_motif_" + i);
        }
    }

    private final ResourceLocation maskSprite;
    private final float[] spriteRect;
    private static final ResourceLocation BASE_SPRITE =
            ResourceLocation.fromNamespaceAndPath("superbia", "item/superbia_sword_base");

    private final float[] maskRect = new float[4];
    private final float[] baseRect = new float[4];
    private final float[][] motifRects = new float[10][4];
    private boolean resolved;
    private boolean logged;

    CosmicUniforms(ResourceLocation maskSprite, float[] spriteRect) {
        this.maskSprite = maskSprite;
        this.spriteRect = spriteRect == null ? new float[]{0.0F, 0.0F, 1.0F, 1.0F} : spriteRect;
    }

    @Override
    public void run() {
        ShaderInstance shader = SuperbiaShaders.COSMIC_SHELL;
        if (shader == null) {
            return;
        }
        if (!this.resolved) {
            this.resolveRects();
        }
        if (!this.logged) {
            this.logged = true;
            LOGGER.info("[cosmic] 覆层开始绘制 spriteRect=({}, {}, {}, {}) maskRect=({}, {}, {}, {}) m0=({}, {}, {}, {})",
                    this.spriteRect[0], this.spriteRect[1], this.spriteRect[2], this.spriteRect[3],
                    this.maskRect[0], this.maskRect[1], this.maskRect[2], this.maskRect[3],
                    this.motifRects[0][0], this.motifRects[0][1], this.motifRects[0][2], this.motifRects[0][3]);
        }

        set(shader, "spriteRect", this.spriteRect);
        set(shader, "maskRect", this.maskRect);
        set(shader, "baseRect", this.baseRect);
        for (int i = 0; i < this.motifRects.length; i++) {
            set(shader, "m" + i, this.motifRects[i]);
        }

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
        Uniform gui = shader.getUniform("guiMode");
        if (gui != null) {
            gui.set(guiMode);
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
        } else {
        }
        TextureAtlasSprite base = lookup.apply(BASE_SPRITE);
        if (base != null) {
            rectOf(base, this.baseRect);
        } else {
        }
        for (int i = 0; i < MOTIF_SPRITES.length; i++) {
            TextureAtlasSprite sprite = lookup.apply(MOTIF_SPRITES[i]);
            if (sprite != null) {
                rectOf(sprite, this.motifRects[i]);
            }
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
