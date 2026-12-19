package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.entity.DarkMatterArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** 暗物质强化箭的渲染：原版箭模型与形状，紫黑配色贴图。 */
public class DarkMatterArrowRenderer extends ArrowRenderer<DarkMatterArrow> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/projectiles/dark_matter_arrow.png");

    public DarkMatterArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(DarkMatterArrow entity) {
        return TEXTURE;
    }
}
