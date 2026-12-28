package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.animal.wolf.WolfModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Starfield overlay for Stellar Hunter Wolf Armor.
 *
 * <p>The vanilla wolf equipment layer draws the blue Superbia base texture from the item's
 * {@code Equippable} asset. This layer submits the same {@code ModelLayers.WOLF_ARMOR}
 * geometry again with {@link SuperbiaRenderTypes#cosmicArmor(Identifier)}, masking stars by
 * the bound armor texture's alpha and using a softened 0.35 opacity so the v2 base texture
 * stays clearly readable. Only drawn for {@link ModItems#SUPERBIA_WOLF_ARMOR}.</p>
 */
public class SuperbiaWolfArmorLayer extends RenderLayer<WolfRenderState, WolfModel> {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/equipment/wolf_body/superbia_wolf.png");

    private final AdultWolfModel armorModel;

    public SuperbiaWolfArmorLayer(RenderLayerParent<WolfRenderState, WolfModel> parent, EntityModelSet models) {
        super(parent);
        this.armorModel = new AdultWolfModel(models.bakeLayer(ModelLayers.WOLF_ARMOR));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords,
                       WolfRenderState state, float yRot, float xRot) {
        ItemStack armor = state.bodyArmorItem;
        if (SuperbiaShaders.COSMIC_ARMOR == null
                || !armor.is(ModItems.SUPERBIA_WOLF_ARMOR.get())) {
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
                this.armorModel,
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
