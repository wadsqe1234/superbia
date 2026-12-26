package com.superbia.client;

import com.superbia.Superbia;
import com.superbia.entity.DarkMatterArrow;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.resources.Identifier;

/** Target 26 ArrowRenderer uses an explicit state object and protected Identifier texture getter. */
public class DarkMatterArrowRenderer extends ArrowRenderer<DarkMatterArrow, ArrowRenderState> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            Superbia.MODID, "textures/entity/projectiles/dark_matter_arrow.png");

    public DarkMatterArrowRenderer(EntityRendererProvider.Context context) {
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
