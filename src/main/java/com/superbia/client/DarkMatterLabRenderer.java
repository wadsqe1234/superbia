package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.superbia.ModItems;
import com.superbia.block.DarkMatterLabBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Dark Matter Lab: floating dark-matter core plus deterministic jagged purple lightning ribbons. */
public class DarkMatterLabRenderer
        implements BlockEntityRenderer<DarkMatterLabBlockEntity, DarkMatterLabRenderer.State> {
    private static final int ARC_PERIOD = 3;
    private static final float HALF_WIDTH = 0.012F;
    private final ItemModelResolver itemModelResolver;

    public DarkMatterLabRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    /** One pre-oriented ribbon half; each lightning segment is drawn as two crossed ribbons. */
    public record Ribbon(Vec3 from, Vec3 to, Vec3 side, float red, float green, float blue, float alpha) {}

    public static class State extends BlockEntityRenderState {
        public final ItemStackRenderState core = new ItemStackRenderState();
        public float bob;
        public float rotation;
        public List<Ribbon> ribbons = List.of();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(DarkMatterLabBlockEntity be, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, cameraPosition, breakProgress);
        if (be.getLevel() == null) {
            return;
        }
        this.itemModelResolver.updateForTopItem(state.core, new ItemStack(ModItems.ARTIFICIAL_DARK_MATTER.get()),
                ItemDisplayContext.FIXED, be.getLevel(), null, 0);
        long gameTime = be.getLevel().getGameTime();
        float time = gameTime + partialTicks;
        state.bob = Mth.sin(time * 0.06F) * 0.10F;
        state.rotation = time * 2.0F;
        long seed = be.getBlockPos().asLong() * 31L + gameTime / ARC_PERIOD;
        RandomSource random = RandomSource.create(seed);
        List<Ribbon> ribbons = new ArrayList<>();
        if (random.nextInt(3) != 0) {
            int bolts = 1 + random.nextInt(2);
            for (int i = 0; i < bolts; i++) {
                buildBolt(ribbons, random);
            }
        }
        state.ribbons = ribbons;
    }

    /** Same random draw order and ribbon geometry as the 1.21.1 renderer. */
    private static void buildBolt(List<Ribbon> out, RandomSource random) {
        Vec3 from = randomInnerPoint(random);
        Vec3 to = randomInnerPoint(random);
        int steps = 7 + random.nextInt(3);
        float flicker = 0.75F + random.nextFloat() * 0.25F;
        float r = 0.72F * flicker;
        float g = 0.52F * flicker;
        float b = flicker;
        float a = 0.85F;
        Vec3 prev = from;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 base = from.lerp(to, t);
            Vec3 p = base.add((random.nextDouble() - 0.5) * 0.22,
                    (random.nextDouble() - 0.5) * 0.22,
                    (random.nextDouble() - 0.5) * 0.22);
            Vec3 dir = p.subtract(prev);
            if (dir.lengthSqr() >= 1.0E-6) {
                dir = dir.normalize();
                Vec3 up = Math.abs(dir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
                Vec3 side1 = dir.cross(up).normalize().scale(HALF_WIDTH);
                Vec3 side2 = dir.cross(side1).normalize().scale(HALF_WIDTH);
                out.add(new Ribbon(prev, p, side1, r, g, b, a));
                out.add(new Ribbon(prev, p, side2, r, g, b, a));
            }
            prev = p;
        }
    }

    private static Vec3 randomInnerPoint(RandomSource random) {
        return new Vec3(0.28 + random.nextDouble() * 0.44, 0.22 + random.nextDouble() * 0.56,
                0.28 + random.nextDouble() * 0.44);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       CameraRenderState camera) {
        if (!state.core.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(0.5D, 0.5D + state.bob, 0.5D);
            poseStack.mulPose(Axis.YP.rotationDegrees(state.rotation));
            poseStack.mulPose(Axis.XP.rotationDegrees(20.0F));
            poseStack.scale(0.9F, 0.9F, 0.9F);
            state.core.submit(poseStack, submitNodeCollector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
        if (!state.ribbons.isEmpty()) {
            submitNodeCollector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
                for (Ribbon ribbon : state.ribbons) {
                    drawRibbon(vc, pose, ribbon);
                }
            });
        }
    }

    private static void drawRibbon(VertexConsumer vc, PoseStack.Pose pose, Ribbon ribbon) {
        Vec3 side = ribbon.side();
        Vec3 a = ribbon.from();
        Vec3 b = ribbon.to();
        quad(vc, pose, a.subtract(side), b.subtract(side), b.add(side), a.add(side),
                ribbon.red(), ribbon.green(), ribbon.blue(), ribbon.alpha());
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a1, Vec3 b1, Vec3 b2, Vec3 a2,
                             float r, float g, float bl, float al) {
        vc.addVertex(pose, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, bl, al);
        vc.addVertex(pose, (float) b1.x, (float) b1.y, (float) b1.z).setColor(r, g, bl, al);
        vc.addVertex(pose, (float) b2.x, (float) b2.y, (float) b2.z).setColor(r, g, bl, al);
        vc.addVertex(pose, (float) a2.x, (float) a2.y, (float) a2.z).setColor(r, g, bl, al);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
