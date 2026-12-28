package com.superbia.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * 物品星空覆层的特殊模型渲染器（目标 26.1.2 的 {@link SpecialModelRenderer} 路径，替代旧线
 * {@code MixinItemRenderer} 在 {@code ItemRenderer.render} 的 HEAD 拦截 + {@code CosmicBakedModel.renderAll}）。
 *
 * <p>流程（与 Re-Avaritia 26.1.2 的 EffectSpecialRenderer 同构）：</p>
 * <ol>
 *   <li>{@code ItemStackRenderState.submit} 在帧提交阶段调用本渲染器的 {@link #submit}；</li>
 *   <li>先把本物品的 time/yaw/pitch/guiMode/spriteRect/maskRect 写进 {@code argument.renderType()} 的 UBO 切片；</li>
 *   <li>用 {@code submitNodeCollector.order(1).submitCustomGeometry(poseStack, renderType, ...)} 把覆层四边形延迟提交。
 *       order=1 让它在物品底图（order=0）之后绘制；在几何回调里先 {@code flushBaseLayers} 把底图批次刷出，
 *       保证“底图先画、星空覆层后叠”的旧顺序（旧线是 {@code buffers.endBatch()} 后再画覆层）；</li>
 *   <li>几何写入用 {@link VertexConsumer#putBakedQuad(PoseStack.Pose, BakedQuad, QuadInstance)}：把 {@link BakedQuad}
 *       的位置/UV/法线解包成 ENTITY 格式顶点（Position/Color/UV0/UV1/UV2/Normal），颜色由 QuadInstance（白色）与
 *       quad 自带颜色相乘，light/overlay 来自当前物品渲染的 lightCoords/overlayCoords。</li>
 * </ol>
 *
 * <p>着色器 {@code cosmic_shell.fsh} 不采样顶点色/UV 以外的物品纹理，只用 UV0 计算遮罩采样位置，
 * 因此这里用物品 sprite 的图集矩形作为四边形 UV 即可正确映射遮罩。</p>
 */
public final class CosmicOverlayRenderer implements SpecialModelRenderer<CosmicOverlayArgument> {
    public static final CosmicOverlayRenderer INSTANCE = new CosmicOverlayRenderer();

    /** 与参考实现一致：物品底图在 order 0，星空覆层在 order 1（稍后绘制）。 */
    private static final int OVERLAY_SUBMIT_ORDER = 1;

    private CosmicOverlayRenderer() {
    }

    @Override
    public void submit(@Nullable CosmicOverlayArgument argument, PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                       int lightCoords, int overlayCoords, boolean hasFoil, int outlineColor) {
        if (argument == null || argument.quads().isEmpty()) {
            return;
        }
        // 1) 写入本 RenderType 的 UBO 切片（绘制时由 SuperbiaShaderUniforms 绑到管线）。
        argument.applyUniforms();
        // 2) 延迟提交自定义几何：RenderType 为 cosmic_shell 或 origin_celestial 管线（TRANSLUCENT → 进入半透明自定义几何批次）。
        submitNodeCollector.order(OVERLAY_SUBMIT_ORDER).submitCustomGeometry(poseStack, argument.renderType(), (pose, buffer) -> {
            // 3) 先刷出物品底图（四种物品 sheet 固定批次），再写覆层；与旧的 endBatch 后再画覆层效果一致。
            flushBaseLayers(hasFoil);
            QuadInstance instance = new QuadInstance();
            instance.setColor(-1);
            instance.setLightCoords(lightCoords);
            instance.setOverlayCoords(overlayCoords);
            for (BakedQuad quad : argument.quads()) {
                buffer.putBakedQuad(pose, quad, instance);
            }
        });
    }

    /**
     * 把物品底图所在的批次刷出，保证“底图先画、星空覆层后叠”。
     *
     * <p><b>为什么必须刷全部四种物品 sheet（且这是覆层此前不可见的根因）：</b>{@code MultiBufferSource.BufferSource}
     * 只有 {@code fixedBuffers}（{@link net.minecraft.client.renderer.RenderBuffers} 预注册的固定批次）和**一块**
     * 共享 {@code sharedBuffer} 之分。物品底图的 RenderType 由烘焙四边形决定
     * （{@code BakedQuad.MaterialInfo.of}: 贴图含半透明像素 → {@code translucentItemSheet}，否则 {@code cutoutItemSheet}；
     * 方块物品用 {@code *BlockItemSheet}），它们都在 {@code fixedBuffers} 里、要等到 {@code BufferSource.endBatch()}
     * 的最后才按固定顺序刷出；而本覆层的 {@code cosmic_shell} RenderType 不在固定批次里，走共享缓冲，在
     * {@code endLastBatch()} 阶段就先被刷出。旧实现只 {@code endBatch(translucentItemSheet())}：本模组的物品贴图
     * （剑/镐/盔甲等）多为硬边 alpha（cutout），底图在 {@code cutoutItemSheet} 里根本没被刷出，于是覆层先画、底图后画
     * 把覆层完全盖住（实机只看到底图，边缘偶见一线覆层）。这里按 Re-Avaritia 26.1.2
     * {@code EffectSpecialRenderer.flushBaseLayers(baseRenderTypes)} 的做法，把四种物品 sheet（含附魔光泽变体）全部提前刷出。</p>
     */
    private static void flushBaseLayers(boolean hasFoil) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return;
        }
        MultiBufferSource.BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
        RenderType[] baseTypes = {
                Sheets.cutoutItemSheet(),
                Sheets.translucentItemSheet(),
                Sheets.cutoutBlockItemSheet(),
                Sheets.translucentBlockItemSheet()
        };
        for (RenderType base : baseTypes) {
            bufferSource.endBatch(base);
            if (hasFoil) {
                bufferSource.endBatch(ItemFeatureRenderer.getFoilRenderType(base, true));
            }
        }
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        // 图元范围由 LayerRenderState.setExtents(...) 提供（见 CosmicOverlayItemModel）。
    }

    @Override
    @Nullable
    public CosmicOverlayArgument extractArgument(ItemStack stack) {
        // 覆层数据来自已烘焙模型 + 运行时图集解析，不能从物品栈单独重建（与参考实现一致返回 null）。
        return null;
    }
}
