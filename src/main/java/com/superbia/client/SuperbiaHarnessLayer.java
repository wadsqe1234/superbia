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
 * {@link SuperbiaRenderTypes#cosmicArmor(Identifier)}, masking stars by the bound harness
 * texture's alpha at the same softened 0.35 opacity as the other Superbia animal armors.
 * Only drawn for {@link ModItems#SUPERBIA_HARNESS}.</p>
 */
public class SuperbiaHarnessLayer extends RenderLayer<HappyGhastRenderState, HappyGhastModel> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/equipment/happy_ghast_body/superbia_harness.png");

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
        RenderType renderType = SuperbiaRenderTypes.cosmicArmor(TEXTURE);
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
