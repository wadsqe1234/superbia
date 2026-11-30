package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.block.PrideCompressorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 物质凝聚器：舱内只有一颗**黑洞球体**（面向相机的软边黑球），缓慢浮动。
 *
 * 按用户要求去掉了吸积盘与光子环，只保留球体本身。
 */
public class PrideCompressorRenderer implements BlockEntityRenderer<PrideCompressorBlockEntity> {
    private static final ResourceLocation VOID_TEX =
            ResourceLocation.fromNamespaceAndPath("superbia", "textures/entity/void_core.png");

    private static final float CORE_RADIUS = 0.22F;

    public PrideCompressorRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PrideCompressorBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) {
            return;
        }
        float time = be.getLevel().getGameTime() + partialTick;
        float bob = Mth.sin(time * 0.05F) * 0.05F;
        float swayX = Mth.sin(time * 0.031F) * 5.0F;
        float swayZ = Mth.cos(time * 0.027F) * 5.0F;

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + bob, 0.5D);
        poseStack.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(swayZ));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(swayX));
        Matrix4f m = poseStack.last().pose();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(VOID_TEX));
        addQuad(vc, m, -CORE_RADIUS, -CORE_RADIUS, CORE_RADIUS, CORE_RADIUS, packedLight);
        poseStack.popPose();
    }

    private void addQuad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int light) {
        vc.addVertex(m, x0, y0, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x1, y0, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x1, y1, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        vc.addVertex(m, x0, y1, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
