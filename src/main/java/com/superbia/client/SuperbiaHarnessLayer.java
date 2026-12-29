package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.animal.ghast.HappyGhastHarnessModel;
import net.minecraft.client.model.animal.ghast.HappyGhastModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HappyGhastRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Starfield overlay for Galaxy Roamer Harness.
 *
 * <p>The vanilla harness equipment layer draws the Superbia base texture from the item's
 * {@code Equippable} asset. This layer submits the matching adult/baby
 * {@code ModelLayers.HAPPY_GHAST_HARNESS} geometry again with
 * {@link SuperbiaRenderTypes#cosmicArmor(Identifier)} at the same softened 0.35 opacity as the
 * other Superbia animal armors, but binds {@link #GOGGLES_MASK} instead of the full harness
 * texture: the mask is opaque only on the goggle UV island (316 texels of 128x128), so the
 * starfield appears solely on the harness goggles. Fragments outside the goggles are discarded
 * before the 26-layer star loop, avoiding the previous full-body fill-rate cost on the huge
 * Happy Ghast. Only drawn for {@link ModItems#SUPERBIA_HARNESS}.</p>
 */
public class SuperbiaHarnessLayer extends RenderLayer<HappyGhastRenderState, HappyGhastModel> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/equipment/happy_ghast_body/superbia_harness.png");
    /** 128x128 overlay mask: opaque white only on the goggle UV island (same UV layout as TEXTURE). */
    public static final Identifier GOGGLES_MASK = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/equipment/happy_ghast_body/superbia_harness_goggles_mask.png");

    private final HappyGhastHarnessModel adultModel;
    private final HappyGhastHarnessModel babyModel;

    public SuperbiaHarnessLayer(RenderLayerParent<HappyGhastRenderState, HappyGhastModel> parent,
                                EntityModelSet models) {
        super(parent);
        this.adultModel = new HappyGhastHarnessModel(models.bakeLayer(ModelLayers.HAPPY_GHAST_HARNESS));
        this.babyModel = new HappyGhastHarnessModel(models.bakeLayer(ModelLayers.HAPPY_GHAST_BABY_HARNESS));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       HappyGhastRenderState state, float yRot, float xRot) {
        ItemStack harness = state.bodyItem;
        if (SuperbiaShaders.COSMIC_ARMOR == null
                || !harness.is(ModItems.SUPERBIA_HARNESS.get())) {
            return;
        }
        RenderType renderType = SuperbiaRenderTypes.cosmicArmor(GOGGLES_MASK);
        SuperbiaShaderUniforms.set(
                renderType,
                SuperbiaShaderUniforms.Effect.COSMIC_ARMOR,
                SuperbiaShaderUniforms.wallTimeSeconds(),
                SuperbiaShaderUniforms.cameraYaw(),
                SuperbiaShaderUniforms.cameraPitch(),
                0.35F,
                0.0F,
                2.0F,
                0.0F,
                null,
                null);
        submitNodeCollector.submitModel(
                state.isBaby ? this.babyModel : this.adultModel,
                state,
                poseStack,
                renderType,
                lightCoords,
                OverlayTexture.NO_OVERLAY,
                0xFFFFFFFF,
                null,
                0,
                null);
    }
}
