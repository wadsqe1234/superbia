package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;

/**
 * Starfield overlay for Starflow Horse Armor.
 *
 * <p>The vanilla {@code HorseArmorLayer} renders the repainted Superbia base texture (ink navy /
 * slate / cyan-glow plates with a gold saddle). This layer adds a deliberately soft starfield on
 * top of the same {@code ModelLayers.HORSE_ARMOR} geometry via
 * {@link SuperbiaRenderTypes#cosmicArmorSurface(ResourceLocation)}: the bound texture's alpha is
 * still the mask, but the opacity is reduced so the base texture stays clearly readable and only
 * a faint sprinkle of stars remains. It is only added to the Horse renderer and only draws for
 * {@link ModItems#SUPERBIA_HORSE_ARMOR}.</p>
 */
public class SuperbiaHorseArmorLayer extends RenderLayer<Horse, HorseModel<Horse>> {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/horse/armor/horse_armor_superbia.png");

    private final HorseModel<Horse> armorModel;

    public SuperbiaHorseArmorLayer(RenderLayerParent<Horse, HorseModel<Horse>> parent, EntityModelSet models) {
        super(parent);
        this.armorModel = new HorseModel<>(models.bakeLayer(ModelLayers.HORSE_ARMOR));
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, Horse horse,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        ItemStack armor = horse.getBodyArmorItem();
        if (SuperbiaShaders.COSMIC_ARMOR == null
                || !armor.is(ModItems.SUPERBIA_HORSE_ARMOR.get())) {
            return;
        }
        MultiBufferSource.BufferSource bufferSource = buffers instanceof MultiBufferSource.BufferSource bs ? bs : null;
        // Flush the vanilla base armor batch first so our co-planar translucent stars are not covered by it.
        if (bufferSource != null) {
            bufferSource.endBatch();
        }
        this.getParentModel().copyPropertiesTo(this.armorModel);
        this.armorModel.prepareMobModel(horse, limbSwing, limbSwingAmount, partialTick);
        this.armorModel.setupAnim(horse, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        RenderType stars = SuperbiaRenderTypes.cosmicArmorSurface(TEXTURE);
        VertexConsumer consumer = buffers.getBuffer(stars);
        this.armorModel.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (bufferSource != null) {
            bufferSource.endBatch(stars);
        }
    }
}
