package com.superbia.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 星空覆层模型。
 *
 * <p>由 {@code MixinItemRenderer} 在 {@code ItemRenderer.render} 的 HEAD 处接管：
 * 先画原版底图并 flush，再在同一 PoseStack 下当场画覆层。</p>
 *
 * <p>覆层网格**不手搓**，而是照参考实现用 {@link ItemModelGenerator#processFrames} +
 * {@link FaceBakery#bakeQuad} 生成与原版物品**完全相同的网格**——这样方向、缩放、
 * 正反面都与物品一致（手搓的 0..1 四边形会因朝向/缩放不同而错位）。</p>
 */
public final class CosmicBakedModel extends BakedModelWrapper<BakedModel> {
    private static final ItemModelGenerator GENERATOR = new ItemModelGenerator();
    private static final FaceBakery BAKERY = new FaceBakery();

    /** 覆写模型 -> 专用遮罩（例如弓的三段拉弓）。 */
    private static final Map<BakedModel, ResourceLocation> OVERRIDE_MASKS = new java.util.IdentityHashMap<>();

    public static void registerOverrideMask(BakedModel model, ResourceLocation mask) {
        OVERRIDE_MASKS.put(model, mask);
    }

    private final ResourceLocation mask;
    private final OverlayStyle style;
    private TextureAtlasSprite sprite;
    private List<BakedQuad> overlayQuads;

    public CosmicBakedModel(BakedModel original, ResourceLocation mask) {
        this(original, mask, OverlayStyle.COSMIC_SHELL);
    }

    public CosmicBakedModel(BakedModel original, ResourceLocation mask, OverlayStyle style) {
        super(original);
        this.mask = mask;
        this.style = style;
    }

    /**
     * 覆层图案风格：默认的 {@link #COSMIC_SHELL} 是球面采样星海（工具 / 材料 / 盔甲等），
     * {@link #CELESTIAL} 是本源核心专属的“群星万象”（多色恒星 + 双黑洞）。
     */
    public enum OverlayStyle {
        COSMIC_SHELL,
        CELESTIAL
    }

    /**
     * 物品属性覆写（例如弓的 pulling/pull）会切换到另一份烘焙模型。
     *
     * <p>覆写目标在烘焙期就被持有为**直接引用**，改 {@code ModifyBakingResult} 里的表项
     * 不会影响它；因此必须在解析结果上再包一层，否则一拉弓就掉回原版渲染。</p>
     */
    @Override
    public net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() {
        net.minecraft.client.renderer.block.model.ItemOverrides inner = this.originalModel.getOverrides();
        return new net.minecraft.client.renderer.block.model.ItemOverrides() {
            private final Map<BakedModel, CosmicBakedModel> cache = new java.util.IdentityHashMap<>();

            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack,
                                      net.minecraft.client.multiplayer.ClientLevel level,
                                      net.minecraft.world.entity.LivingEntity entity, int seed) {
                BakedModel resolved = inner.resolve(model, stack, level, entity, seed);
                if (resolved == model || resolved instanceof CosmicBakedModel) {
                    return resolved;
                }
                ResourceLocation m = OVERRIDE_MASKS.getOrDefault(resolved, CosmicBakedModel.this.mask);
                return this.cache.computeIfAbsent(resolved, r -> new CosmicBakedModel(r, m, CosmicBakedModel.this.style));
            }
        };
    }

    /** 接管后的完整绘制。 */
    public void renderAll(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poseStack,
                          MultiBufferSource buffers, int packedLight, int packedOverlay, BakedModel model) {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer itemRenderer = mc.getItemRenderer();

        // 1) 原版底图（任何上下文都要画，否则图标会整个消失）
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (RenderType renderType : pass.getRenderTypes(stack, true)) {
                itemRenderer.renderModelLists(pass, stack, packedLight, packedOverlay, poseStack,
                        buffers.getBuffer(renderType));
            }
        }
        if (!(buffers instanceof MultiBufferSource.BufferSource bufferSource)) {
            return;
        }
        // 2) 先把底图 flush，后续绘制的姿态就是当前这个
        bufferSource.endBatch();

        // 3) 覆层
        TextureAtlasSprite sprite = this.sprite();
        if (sprite == null) {
            return;
        }
        RenderType cosmic;
        if (this.style == OverlayStyle.CELESTIAL) {
            if (com.superbia.client.SuperbiaShaders.ORIGIN_CELESTIAL == null) {
                return;
            }
            cosmic = com.superbia.client.SuperbiaRenderTypes.celestialShell(this.mask, this.spriteRect(sprite));
        } else {
            if (com.superbia.client.SuperbiaShaders.COSMIC_SHELL == null) {
                return;
            }
            cosmic = com.superbia.client.SuperbiaRenderTypes.cosmicShell(this.mask, this.spriteRect(sprite));
        }
        // guiMode 由 CosmicUniforms 在批次 flush 时按投影矩阵现算（见那里的注释）
        VertexConsumer consumer = buffers.getBuffer(cosmic);
        itemRenderer.renderQuadList(poseStack, consumer, this.overlayQuads(sprite), stack, packedLight, packedOverlay);
        bufferSource.endBatch(cosmic);
    }

    /** 物品贴图 sprite（图集已拼接，首次使用时取）。 */
    private TextureAtlasSprite sprite() {
        if (this.sprite == null) {
            List<BakedQuad> quads = this.originalModel.getQuads(null, null, RandomSource.create(42L));
            if (quads.isEmpty()) {
                for (Direction dir : Direction.values()) {
                    quads = this.originalModel.getQuads(null, dir, RandomSource.create(42L));
                    if (!quads.isEmpty()) {
                        break;
                    }
                }
            }
            if (!quads.isEmpty()) {
                this.sprite = quads.get(0).getSprite();
            }
        }
        return this.sprite;
    }

    private static float[] spriteRect(TextureAtlasSprite sprite) {
        return new float[]{sprite.getU0(), sprite.getV0(),
                sprite.getU1() - sprite.getU0(), sprite.getV1() - sprite.getV0()};
    }

    /**
     * 用原版生成器烘出与物品一致的网格（照参考实现 {@code RenderUtils.bakeItem}）。
     */
    private List<BakedQuad> overlayQuads(TextureAtlasSprite sprite) {
        if (this.overlayQuads == null) {
            List<BakedQuad> quads = new ArrayList<>();
            List<BlockElement> elements = GENERATOR.processFrames(0, "layer0", sprite.contents());
            SimpleModelState state = new SimpleModelState(new com.mojang.math.Transformation(new Matrix4f()));
            for (BlockElement element : elements) {
                for (Map.Entry<Direction, net.minecraft.client.renderer.block.model.BlockElementFace> entry
                        : element.faces.entrySet()) {
                    quads.add(BAKERY.bakeQuad(element.from, element.to, entry.getValue(), sprite,
                            entry.getKey(), state, element.rotation, element.shade));
                }
            }
            this.overlayQuads = quads;
        }
        return this.overlayQuads;
    }
}
