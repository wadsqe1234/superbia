package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.entity.SuperbiaArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** 傲慢之箭的渲染：原版箭模型 + 冷钢配色贴图。 */
public class SuperbiaArrowRenderer extends ArrowRenderer<SuperbiaArrow> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/projectiles/superbia_arrow.png");

    public SuperbiaArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(SuperbiaArrow entity) {
        return TEXTURE;
    }
}
