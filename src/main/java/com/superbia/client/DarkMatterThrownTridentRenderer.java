package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.superbia.DarkMatterTridentSync;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.projectile.TridentModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.entity.state.ThrownTridentRenderState;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;

/**
 * Target-native replacement for the legacy texture-selector mixin. Vanilla 26 extracts a state
 * and submits the trident model itself, so the dark-matter flag lives on a render-state subclass.
 * Geometry, flight pose, outline/light and foil rendering remain identical to vanilla; only the
 * texture changes for artificial dark-matter tridents.
 */
public final class DarkMatterThrownTridentRenderer extends EntityRenderer<ThrownTrident, ThrownTridentRenderState> {
    public static final Identifier DM_TRIDENT_TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/artificial_dark_matter_trident.png");
    private final TridentModel model;

    public DarkMatterThrownTridentRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new TridentModel(context.bakeLayer(ModelLayers.TRIDENT));
    }

    /** Extra extracted flag; all vanilla fields stay on the target superclass state. */
    public static final class DarkMatterTridentRenderState extends ThrownTridentRenderState {
        boolean darkMatter;
    }

    @Override
    public ThrownTridentRenderState createRenderState() {
        return new DarkMatterTridentRenderState();
    }

    @Override
    public void extractRenderState(ThrownTrident entity, ThrownTridentRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.yRot = entity.getYRot(partialTicks);
        state.xRot = entity.getXRot(partialTicks);
        state.isFoil = entity.isFoil();
        if (state instanceof DarkMatterTridentRenderState darkState) {
            darkState.darkMatter = DarkMatterTridentSync.isArtificialDarkMatter(entity)
                    || entity.getWeaponItem().is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get());
        }
    }

    @Override
    public void submit(ThrownTridentRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        boolean darkMatter = state instanceof DarkMatterTridentRenderState darkState && darkState.darkMatter;
        Identifier texture = darkMatter ? DM_TRIDENT_TEXTURE : ThrownTridentRenderer.TRIDENT_LOCATION;
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yRot - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(state.xRot + 90.0F));
        collector.order(0).submitModel(this.model, Unit.INSTANCE, poseStack, texture, state.lightCoords,
                OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        if (state.isFoil) {
            collector.order(1).submitModel(this.model, Unit.INSTANCE, poseStack,
                    ItemFeatureRenderer.getFoilRenderType(this.model.renderType(texture), false),
                    state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        }
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
}
