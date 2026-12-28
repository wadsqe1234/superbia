package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;

/**
 * Starfield overlay for Stellar Hunter Wolf Armor.
 *
 * <p>The vanilla {@code WolfArmorLayer} draws the repainted Superbia base texture (ink navy /
 * slate / cyan-glow plates with bronze-gold straps and undercoat) after our mixin makes
 * {@code Wolf.hasArmor()} recognize the item. This layer adds a deliberately soft starfield on
 * the same {@code ModelLayers.WOLF_ARMOR} geometry via
 * {@link SuperbiaRenderTypes#cosmicArmorSurface(ResourceLocation)}: the bound texture's alpha is
 * still the mask, but the opacity is reduced so the base texture stays clearly readable and only
 * a faint sprinkle of stars remains. Only added to the Wolf renderer and only draws for
 * {@link ModItems#SUPERBIA_WOLF_ARMOR}.</p>
 */
public class SuperbiaWolfArmorLayer extends RenderLayer<Wolf, WolfModel<Wolf>> {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/wolf/wolf_armor_superbia.png");

    private final WolfModel<Wolf> armorModel;

    public SuperbiaWolfArmorLayer(RenderLayerParent<Wolf, WolfModel<Wolf>> parent, EntityModelSet models) {
        super(parent);
        this.armorModel = new WolfModel<>(models.bakeLayer(ModelLayers.WOLF_ARMOR));
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, Wolf wolf,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        ItemStack armor = wolf.getBodyArmorItem();
        if (SuperbiaShaders.COSMIC_ARMOR == null
                || !armor.is(ModItems.SUPERBIA_WOLF_ARMOR.get())) {
            return;
        }
        MultiBufferSource.BufferSource bufferSource = buffers instanceof MultiBufferSource.BufferSource bs ? bs : null;
        if (bufferSource != null) {
            bufferSource.endBatch();
        }
        this.getParentModel().copyPropertiesTo(this.armorModel);
        this.armorModel.prepareMobModel(wolf, limbSwing, limbSwingAmount, partialTick);
        this.armorModel.setupAnim(wolf, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        RenderType stars = SuperbiaRenderTypes.cosmicArmorSurface(TEXTURE);
        VertexConsumer consumer = buffers.getBuffer(stars);
        this.armorModel.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY);
        if (bufferSource != null) {
            bufferSource.endBatch(stars);
        }
    }
}
