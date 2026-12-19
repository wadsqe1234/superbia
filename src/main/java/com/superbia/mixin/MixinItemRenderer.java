package com.superbia.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.superbia.ModItems;
import com.superbia.client.DarkMatterVanillaRenderer;
import com.superbia.client.model.CosmicBakedModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 物品渲染的两个接管点（均在 {@code ItemRenderer.render} 的 HEAD，直接取消原版流程）。
 *
 * <ol>
 *   <li><b>星空覆层</b>（既有逻辑）：模型是 {@link CosmicBakedModel} 时走自定义星空叠加渲染。</li>
 *   <li><b>人造暗物质三叉戟的 2D 平面图标</b>：GUI / 地面 / 物品展示框沿用原版三叉戟的“平面图标”
 *       特点，但改用模组自绘的暗紫 16×16 贴图（{@code artificial_dark_matter_trident_flat} 模型，
 *       在 {@code SuperbiaClient.registerAdditionalModels} 里额外注册）。手持与投掷姿态的模型仍是
 *       builtin/entity，由 {@link DarkMatterVanillaRenderer} 画暗紫 3D 三叉戟。</li>
 * </ol>
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void superbia$takeOverCosmic(ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                         PoseStack poseStack, MultiBufferSource buffers,
                                         int packedLight, int packedOverlay, BakedModel model,
                                         CallbackInfo ci) {
        // ── 人造暗物质三叉戟：GUI / GROUND / FIXED 用平面图标（与原版三叉戟一致的呈现方式）──
        if (stack.is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())
                && (context == ItemDisplayContext.GUI || context == ItemDisplayContext.GROUND
                        || context == ItemDisplayContext.FIXED)) {
            ci.cancel();
            BakedModel flat = Minecraft.getInstance().getModelManager()
                    .getModel(DarkMatterVanillaRenderer.DM_TRIDENT_FLAT_MODEL);
            ItemRenderer self = (ItemRenderer) (Object) this;
            poseStack.pushPose();
            BakedModel transformed = ClientHooks.handleCameraTransforms(poseStack, flat, context, leftHand);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            for (BakedModel pass : transformed.getRenderPasses(stack, true)) {
                for (RenderType type : pass.getRenderTypes(stack, true)) {
                    VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buffers, type, true, stack.hasFoil());
                    self.renderModelLists(pass, stack, packedLight, packedOverlay, poseStack, vc);
                }
            }
            poseStack.popPose();
            return;
        }

        // ── 星空覆层（照参考实现：pushPose → handleCameraTransforms → translate(-0.5) → 底图 → 覆层 → popPose）──
        if (!(model instanceof CosmicBakedModel cosmic)) {
            return;
        }
        ci.cancel();
        poseStack.pushPose();
        BakedModel transformed = ClientHooks.handleCameraTransforms(poseStack, model, context, leftHand);
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        cosmic.renderAll(stack, context, leftHand, poseStack, buffers, packedLight, packedOverlay, transformed);
        poseStack.popPose();
    }
}
