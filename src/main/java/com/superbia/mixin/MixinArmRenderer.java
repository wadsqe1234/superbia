package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.client.StarVeilLayer;
import com.superbia.client.SuperbiaRenderTypes;
import com.superbia.client.SuperbiaShaders;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称手臂覆层。
 *
 * <p>接入点是 {@code PlayerRenderer#renderRightHand / renderLeftHand} 的尾部——
 * 这两条是**第一人称手臂的唯一绘制入口**（`ItemInHandRenderer#renderPlayerArm` 调它们），
 * 且调用时 PoseStack 已由 vanilla 摆好、模型姿态也已就绪。</p>
 *
 * <p>第一人称手臂实际由私有方法 {@code renderHand} 绘制；注入点保持为对外的
 * {@code renderRightHand / renderLeftHand} 尾部。</p>
 */
@Mixin(PlayerRenderer.class)
public abstract class MixinArmRenderer {

    @Inject(method = "renderRightHand", at = @At("TAIL"), require = 0)
    private void superbia$rightHandOverlay(PoseStack poseStack, MultiBufferSource buffers, int light,
                                           AbstractClientPlayer player, CallbackInfo ci) {
        draw(false, poseStack, buffers, light, player);
    }

    @Inject(method = "renderLeftHand", at = @At("TAIL"), require = 0)
    private void superbia$leftHandOverlay(PoseStack poseStack, MultiBufferSource buffers, int light,
                                          AbstractClientPlayer player, CallbackInfo ci) {
        draw(true, poseStack, buffers, light, player);
    }

    private void draw(boolean left, PoseStack poseStack, MultiBufferSource buffers, int light,
                      AbstractClientPlayer player) {
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (Minecraft.getInstance().options.getCameraType() != CameraType.FIRST_PERSON) {
            return;
        }
        if (!StarVeilLayer.wearsFullSet(player) || player.isInvisible()) {
            return;
        }
        PlayerRenderer self = (PlayerRenderer) (Object) this;
        if (!(self.getModel() instanceof PlayerModel<?> raw) || !(buffers instanceof MultiBufferSource.BufferSource source)) {
            return;
        }
        @SuppressWarnings("unchecked")
        PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>) raw;
        source.endBatch();
        VertexConsumer vc = buffers.getBuffer(SuperbiaRenderTypes.COSMIC_ARMOR);
        // Cover both skin layers: the base arm and the outer sleeve/second-layer geometry.
        (left ? model.leftArm : model.rightArm).render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
        (left ? model.leftSleeve : model.rightSleeve).render(poseStack, vc, light, OverlayTexture.NO_OVERLAY);
        source.endBatch(SuperbiaRenderTypes.COSMIC_ARMOR);
    }
}
