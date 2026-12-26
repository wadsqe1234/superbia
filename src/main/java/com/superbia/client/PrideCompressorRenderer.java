package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.superbia.block.PrideCompressorBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Pride Compressor: camera-facing soft-edged void sphere quad, target extract/submit renderer. */
public class PrideCompressorRenderer
        implements BlockEntityRenderer<PrideCompressorBlockEntity, PrideCompressorRenderer.State> {
    private static final Identifier VOID_TEX = Identifier.fromNamespaceAndPath("superbia", "textures/entity/void_core.png");
    private static final float CORE_RADIUS = 0.22F;

    public PrideCompressorRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static class State extends BlockEntityRenderState {
        public float bob;
        public float swayX;
        public float swayZ;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PrideCompressorBlockEntity be, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPosition, breakProgress);
        if (be.getLevel() == null) {
            return;
        }
        float time = be.getLevel().getGameTime() + partialTicks;
        state.bob = Mth.sin(time * 0.05F) * 0.05F;
        state.swayX = Mth.sin(time * 0.031F) * 5.0F;
        state.swayZ = Mth.cos(time * 0.027F) * 5.0F;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + state.bob, 0.5D);
        poseStack.mulPose(camera.orientation);
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.swayZ));
        poseStack.mulPose(Axis.XP.rotationDegrees(state.swayX));
        submitNodeCollector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(VOID_TEX), (pose, vc) -> {
            addQuad(vc, pose, -CORE_RADIUS, -CORE_RADIUS, CORE_RADIUS, CORE_RADIUS, state.lightCoords);
        });
        poseStack.popPose();
    }

    private static void addQuad(VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float x1, float y1, int light) {
        vc.addVertex(pose, x0, y0, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(pose, x1, y0, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(pose, x1, y1, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, 1.0F);
        vc.addVertex(pose, x0, y1, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
