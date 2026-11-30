package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import com.superbia.client.SuperbiaRenderTypes;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 刀身星空叠加层（**当前启用的稳定版本**：贴图版，无着色器）。
 *
 * 实现：在 {@code ItemRenderer.render(...)} 的唯一一处 {@code popPose()} 之前，
 * 用**原版** {@code RenderType.entityTranslucent} 叠加一张星空贴图。
 * 星星已烘焙在刀身 44 格内（`gen_stars.py` 生成，64x64 双层、48 帧无缝循环）。
 *
 * 动画：贴图是 64x3072 的 48 帧竖条，**无 mcmeta**；这里按帧切 UV。
 *   —— 裸纹理挂 mcmeta 会让 UV 0..1 覆盖整条竖条（表现出来就是"一排条纹"）。
 *
 * 无缝循环：生成器让每颗星一个循环内的位移 = 画布高度的整数倍，
 *   所以第 48 帧与第 0 帧像素级一致，播放时看不到"跳回重播"。
 *
 * 视差（Avaritia 那种"转视角星星跟着走"）**尚未实现**：
 *   相关实验代码与结论见 README「视差实验」一节，留作独立课题。
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {
    /** 星空竖条的帧数（= 贴图高度 / 贴图宽度）。当前 64x3072 → 48 帧。 */
    private static final int FRAMES = 48;
    /** 每帧持续毫秒（48 帧 x 50ms = 2.4 秒一轮，且循环无缝）。 */
    private static final long FRAME_MS = 50L;

    @Inject(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V",
                    shift = At.Shift.BEFORE),
            require = 0)
    private void superbia$cosmicOverlay(ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                        PoseStack poseStack, MultiBufferSource buffers,
                                        int packedLight, int packedOverlay, BakedModel model,
                                        CallbackInfo ci) {
        if (stack.isEmpty()) {
            return;
        }

        // 支持多物品：剑与骄傲锭共用同一套叠加渲染，只是星空贴图不同
        ResourceLocation tex;
        if (stack.is(ModItems.SUPERBIA_SWORD.get())) {
            tex = SuperbiaRenderTypes.STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_INGOT.get())) {
            tex = SuperbiaRenderTypes.INGOT_STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_NUGGET.get())) {
            tex = SuperbiaRenderTypes.NUGGET_STAR_OVERLAY;

        } else if (stack.is(ModItems.SUPERBIA_PICKAXE.get())) {
            tex = SuperbiaRenderTypes.PICKAXE_STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_AXE.get())) {
            tex = SuperbiaRenderTypes.AXE_STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_SHOVEL.get())) {
            tex = SuperbiaRenderTypes.SHOVEL_STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_HOE.get())) {
            tex = SuperbiaRenderTypes.HOE_STAR_OVERLAY;
        } else if (stack.is(ModItems.SUPERBIA_BOW.get())) {
            tex = SuperbiaRenderTypes.BOW_STAR_OVERLAY;
        } else {
            return;
        }

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(tex));

        int frame = (int) ((Util.getMillis() / FRAME_MS) % FRAMES);
        float v0 = (float) frame / FRAMES;
        float v1 = (float) (frame + 1) / FRAMES;

        // 只画**朝向相机**的那一片（两片都画会叠成约 41% 的染色，盖住剑身材质）。
        //
        // 坐标系要点：poseStack.last().pose() 是「物品局部 → 视空间」，
        // 因此相机在视空间里就是原点 (0,0,0)。把它反变换到物品局部空间，
        // 看它落在 z > 0.5（正面）还是 z < 0.5（背面）。
        // 之前误用世界坐标的相机位置，方向判断全乱 —— 表现为"某些朝向像染色玻璃、某些朝向什么都没有"。
        // GUI/物品栏是正交投影、没有真实眼睛位置，固定画正面。
        float z;
        if (context == ItemDisplayContext.GUI) {
            z = 0.53200F;
        } else {
            Matrix4f inv = new Matrix4f(poseStack.last().pose()).invert();
            Vector3f eyeLocal = inv.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
            z = eyeLocal.z >= 0.5F ? 0.53200F : 0.46800F;
        }

        quad(poseStack, consumer, packedLight, packedOverlay, z, v0, v1);
    }

    /** 块坐标 0..1 的四边形；UV 只取竖条中的一帧。 */
    private static void quad(PoseStack poseStack, VertexConsumer consumer, int light, int overlay,
                             float z, float v0, float v1) {
        Matrix4f m = poseStack.last().pose();
        consumer.addVertex(m, 0.0F, 1.0F, z).setColor(255, 255, 255, 255)
                .setUv(0.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(m, 1.0F, 1.0F, z).setColor(255, 255, 255, 255)
                .setUv(1.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(m, 1.0F, 0.0F, z).setColor(255, 255, 255, 255)
                .setUv(1.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(m, 0.0F, 0.0F, z).setColor(255, 255, 255, 255)
                .setUv(0.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0F, 0.0F, 1.0F);
    }
}
