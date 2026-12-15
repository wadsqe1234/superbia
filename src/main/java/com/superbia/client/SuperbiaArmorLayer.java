package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.client.model.SuperbiaArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 傲慢盔甲**表面**的星空特效层：着色器产生的星空叠在盔甲材质之上，**盔甲贴图本身不动**。
 *
 * <h2>三条硬约束（缺一个就是之前的失败现象）</h2>
 * <ol>
 *   <li><b>几何与盔甲逐像素一致</b> —— 见 {@link SuperbiaArmorModel}（外层 1.0 / 内层 0.5，腿部 {@code extend(-0.1F)}）；</li>
 *   <li><b>渲染状态</b> —— {@code LEQUAL} + {@code VIEW_OFFSET_Z_LAYERING} + 不写深度，
 *       见 {@link SuperbiaRenderTypes#cosmicArmor(ResourceLocation)}；</li>
 *   <li><b>绘制顺序</b> —— 先 {@code endBatch()} 把前面的批次（含原版盔甲层）刷出去，
 *       否则盔甲可能晚于特效绘制、用不透明像素把特效盖掉（与 {@link StarVeilLayer} 对皮肤罩层的手法相同）。</li>
 * </ol>
 *
 * <h2>哪些像素格出星点：由遮罩图决定</h2>
 * 绑定给着色器 {@code Sampler0} 的不是盔甲贴图，而是**像素格遮罩**
 * （{@link SuperbiaRenderTypes#STAR_CELLS_OUTER} / {@link SuperbiaRenderTypes#STAR_CELLS_INNER}）。
 * {@code useMask=2} 分支直接采样它的 alpha：遮罩里有的像素才发光，其余 discard。
 * 遮罩与盔甲同一个 64×32 UV 布局，由 {@code tools/pixelgen/gen_armor_star_cells.py} 生成，
 * 也可以直接手改 PNG。换图案只改这两个常量（或直接改图），不需要碰代码逻辑。
 */
public class SuperbiaArmorLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** 渲染顺序与原版盔甲层一致（胸 → 腿 → 靴 → 头）。 */
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HEAD
    };

    private final SuperbiaArmorModel outerModel;
    private final SuperbiaArmorModel innerModel;

    public SuperbiaArmorLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
                              EntityModelSet models) {
        super(parent);
        this.outerModel = SuperbiaArmorModel.outer(models);
        this.innerModel = SuperbiaArmorModel.inner(models);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        // §12 的教训：着色器没装载时直接不画，让"没效果"退化成"没有星空"而不是崩游戏
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (!StarVeilLayer.wearsFullSet(player) || player.isInvisible()) {
            return;
        }

        var bufferSource = buffers instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource bs
                ? bs : null;
        // 关键：先把原版盔甲等已提交批次画出去，否则它们可能晚于特效、把特效盖掉
        if (bufferSource != null) {
            bufferSource.endBatch();
        }

        // 物品栏等 GUI 用单独的遮罩（默认与世界上相同）
        boolean inGui = SuperbiaRenderTypes.isOrthographic();

        for (EquipmentSlot slot : ARMOR_SLOTS) {
            boolean inner = slot == EquipmentSlot.LEGS;
            SuperbiaArmorModel model = inner ? this.innerModel : this.outerModel;
            // 姿态：与原版盔甲层同一条公共入口（复制玩家模型全部部件的位移/旋转/缩放）
            this.getParentModel().copyPropertiesTo(model);
            model.showOnly(slot);

            ResourceLocation cells = inGui
                    ? (inner ? SuperbiaRenderTypes.STAR_CELLS_GUI_INNER : SuperbiaRenderTypes.STAR_CELLS_GUI_OUTER)
                    : (inner ? SuperbiaRenderTypes.STAR_CELLS_INNER : SuperbiaRenderTypes.STAR_CELLS_OUTER);
            VertexConsumer consumer = buffers.getBuffer(SuperbiaRenderTypes.cosmicArmor(cells));
            model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }

        if (bufferSource != null) {
            bufferSource.endBatch(SuperbiaRenderTypes.cosmicArmor(
                    inGui ? SuperbiaRenderTypes.STAR_CELLS_GUI_INNER : SuperbiaRenderTypes.STAR_CELLS_INNER));
            bufferSource.endBatch(SuperbiaRenderTypes.cosmicArmor(
                    inGui ? SuperbiaRenderTypes.STAR_CELLS_GUI_OUTER : SuperbiaRenderTypes.STAR_CELLS_OUTER));
        }
    }
}
