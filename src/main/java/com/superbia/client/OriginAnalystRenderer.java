package com.superbia.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.superbia.block.OriginAnalystBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * 本源解析器：玻璃舱内**轮播展示九大核心**。
 *
 * 每 3 秒（60 tick）换一个核心，切换瞬间做一次轻微的"弹入"缩放；
 * 平时核心持续自转并微微晃动。
 */
public class OriginAnalystRenderer implements BlockEntityRenderer<OriginAnalystBlockEntity> {
    private static final int PERIOD = 60;          // 3 秒
    private static final int SWAP_TICKS = 8;       // 切换动画时长

    public OriginAnalystRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(OriginAnalystBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (be.getLevel() == null) {
            return;
        }
        long time = be.getLevel().getGameTime();
        int count = OriginAnalystBlockEntity.CONVERSIONS.length;
        int index = (int) ((time / PERIOD) % count);
        int phase = (int) (time % PERIOD);

        ItemStack stack = new ItemStack(OriginAnalystBlockEntity.CONVERSIONS[index][1]);
        float t = time + partialTick;

        // 切换瞬间的弹入：从 0.7 快速放大到 1.0
        float pop = 1.0F;
        if (phase < SWAP_TICKS) {
            float k = (phase + partialTick) / SWAP_TICKS;
            pop = 0.72F + 0.28F * Mth.sin(k * (float) Math.PI * 0.5F);
        }

        float bob = Mth.sin(t * 0.06F) * 0.05F;
        float swayX = Mth.sin(t * 0.034F) * 8.0F;
        float swayZ = Mth.cos(t * 0.029F) * 8.0F;
        float spin = t * 2.0F;

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D + bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(swayX));
        poseStack.mulPose(Axis.ZP.rotationDegrees(swayZ));
        poseStack.scale(0.85F * pop, 0.85F * pop, 0.85F * pop);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                poseStack, buffer, be.getLevel(), 0);
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
