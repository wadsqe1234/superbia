package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.entity.SuperbiaArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.resources.Identifier;

/** 傲慢之箭的渲染：原版箭模型 + 冷钢配色贴图。 */
public class SuperbiaArrowRenderer extends ArrowRenderer<SuperbiaArrow, ArrowRenderState> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/projectiles/superbia_arrow.png");

    public SuperbiaArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ArrowRenderState createRenderState() {
        return new ArrowRenderState();
    }

    @Override
    protected Identifier getTextureLocation(ArrowRenderState state) {
        return TEXTURE;
    }
}
