package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.client.StarVeilLayer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称**空手手臂**的星空覆层。
 *
 * <h2>实现方式（已从 {@code @Redirect} 改为 {@code @Inject}）</h2>
 * 原版 {@code renderHand} 打完手臂后，我们在 {@code @At("TAIL")} 再画一遍手臂与袖子，
 * 只是换用星空材质 —— 因为用的是同一份 {@code PoseStack} 与光照参数，
 * 星星会精确贴着手臂，并完全跟随原版的呼吸/摆动动画。
 *
 * <p>相比 {@code @Redirect}（会接管 {@code ModelPart.render} 调用、冲突面大），
 * {@code @Inject(TAIL)} 只是"额外多画一层"，即使与其它模组的渲染改动共存也不会互相抢占。</p>
 *
 * <p>只有"穿齐四件套"且非隐身时生效；{@code require = 0} 保证注入失败时降级为"没有星空层"。</p>
 */
@Mixin(PlayerRenderer.class)
public abstract class MixinPlayerRenderer {

    @Inject(method = "renderHand", at = @At("TAIL"), require = 0)
    private void superbia$starArm(PoseStack pose, MultiBufferSource buffers, int light,
                                  AbstractClientPlayer player, ModelPart arm, ModelPart sleeve,
                                  CallbackInfo ci) {
        if (player == null || player.isInvisible() || !StarVeilLayer.wearsFullSet(player)) {
            return;
        }
        VertexConsumer stars = buffers.getBuffer(
                RenderType.entityTranslucentEmissive(StarVeilLayer.currentTexture()));
        arm.render(pose, stars, light, OverlayTexture.NO_OVERLAY);
        sleeve.render(pose, stars, light, OverlayTexture.NO_OVERLAY);
    }
}
