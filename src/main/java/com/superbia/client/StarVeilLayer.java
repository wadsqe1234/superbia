package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * 全套傲慢盔甲时的**皮肤罩层**（贴身体的那一层星空）。
 *
 * <p>做法：把玩家模型（{@code PlayerModel}）用我们的 {@code cosmic_armor} 着色器再画一遍——
 * 程序化星空按视线方向采样，因此不需要任何逐帧贴图。
 * 因为是同一个模型、同一套骨骼，星空会**完全跟随玩家动作**（走路、挥手、潜行都跟着变形）。</p>
 *
 * <p>这里只画"皮肤层"；**盔甲表面**的星空是另一层：
 * {@link SuperbiaArmorLayer}（共面叠加，见 cosmic-shell-status §16）。
 * 两者用的是同一个着色器。</p>
 */
public class StarVeilLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public StarVeilLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** 是否穿齐四件套（皮肤罩层与盔甲表面层共用这个门控）。 */
    public static boolean wearsFullSet(AbstractClientPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        // 着色器没装载时直接不画：RenderType 里若是 null shader，
        // 批次提交时会在 VertexBuffer 里 NPE（曾导致切第三人称直接崩游戏）
        if (SuperbiaShaders.COSMIC_ARMOR == null) {
            return;
        }
        if (!wearsFullSet(player) || player.isInvisible()) {
            return;
        }
        var parent = this.getParentModel();
        var bufferSource = buffers instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource bs
                ? bs : null;

        // 先把前面的批次（原版盔甲等）刷出去，保证罩层画在它们之后
        if (bufferSource != null) {
            bufferSource.endBatch();
        }
        VertexConsumer skinConsumer = buffers.getBuffer(SuperbiaRenderTypes.COSMIC_ARMOR);
        parent.renderToBuffer(poseStack, skinConsumer, packedLight,
                OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (bufferSource != null) {
            bufferSource.endBatch(SuperbiaRenderTypes.COSMIC_ARMOR);
        }
    }
}
