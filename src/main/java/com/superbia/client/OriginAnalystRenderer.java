package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.superbia.block.OriginAnalystBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Origin Analyst: rotating/floating carousel of nine cores, target extract/submit renderer. */
public class OriginAnalystRenderer
        implements BlockEntityRenderer<OriginAnalystBlockEntity, OriginAnalystRenderer.State> {
    private static final int PERIOD = 60;
    private static final int SWAP_TICKS = 8;
    private final ItemModelResolver itemModelResolver;

    public OriginAnalystRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    public static class State extends BlockEntityRenderState {
        public final ItemStackRenderState item = new ItemStackRenderState();
        public float bob;
        public float swayX;
        public float swayZ;
        public float spin;
        public float scale = 0.85F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(OriginAnalystBlockEntity be, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPosition, breakProgress);
        if (be.getLevel() == null) {
            return;
        }
        long gameTime = be.getLevel().getGameTime();
        int count = OriginAnalystBlockEntity.CONVERSIONS.length;
        int index = (int) ((gameTime / PERIOD) % count);
        int phase = (int) (gameTime % PERIOD);
        this.itemModelResolver.updateForTopItem(state.item, new ItemStack(OriginAnalystBlockEntity.CONVERSIONS[index][1]),
                ItemDisplayContext.FIXED, be.getLevel(), null, 0);
        float t = gameTime + partialTicks;
        float pop = 1.0F;
        if (phase < SWAP_TICKS) {
            float k = (phase + partialTicks) / SWAP_TICKS;
            pop = 0.72F + 0.28F * Mth.sin(k * (float) Math.PI * 0.5F);
        }
        state.bob = Mth.sin(t * 0.06F) * 0.05F;
        state.swayX = Mth.sin(t * 0.034F) * 8.0F;
        state.swayZ = Mth.cos(t * 0.029F) * 8.0F;
        state.spin = t * 2.0F;
        state.scale = 0.85F * pop;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       CameraRenderState camera) {
        if (state.item.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + state.bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(state.spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(state.swayX));
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.swayZ));
        poseStack.scale(state.scale, state.scale, state.scale);
        state.item.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
