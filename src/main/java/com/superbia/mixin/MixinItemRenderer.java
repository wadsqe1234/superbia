package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.client.model.CosmicBakedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 星空覆层的接管点（照参考实现：{@code @At("HEAD")} + 取消原版流程）。
 *
 * <pre>
 * pushPose → handleCameraTransforms → translate(-0.5) → 底图 → endBatch
 *          → 覆层 → endBatch → popPose
 * </pre>
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$takeOverCosmic(ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                         PoseStack poseStack, MultiBufferSource buffers,
                                         int packedLight, int packedOverlay, BakedModel model,
                                         CallbackInfo ci) {
        if (!(model instanceof CosmicBakedModel cosmic)) {
            return;
        }
        ci.cancel();
        poseStack.pushPose();
        BakedModel transformed = ClientHooks.handleCameraTransforms(poseStack, model, context, leftHand);
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        cosmic.renderAll(stack, context, leftHand, poseStack, buffers, packedLight, packedOverlay, transformed);
        poseStack.popPose();
    }
}
