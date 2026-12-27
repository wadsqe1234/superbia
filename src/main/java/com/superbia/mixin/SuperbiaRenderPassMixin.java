package com.superbia.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.superbia.client.SuperbiaShaderUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 记录“当前激活的渲染管线”：{@code RenderPass.setPipeline} 的 HEAD。
 *
 * <p>目标 {@code RenderType.draw(MeshData)} 先 {@code renderPass.setPipeline(this.state.pipeline)}，随后
 * {@code RenderSystem.bindDefaultUniforms(renderPass)}。本注入让 {@link SuperbiaShaderUniforms#bindIfSuperbia}
 * 能在绑定默认 uniform 时按管线身份认出本模组的着色器族（cosmic_shell / cosmic_armor / nuke_fx / energy_shield）
 * 并绑定对应的 {@code SuperbiaParams} UBO 切片。与 Re-Avaritia 26.1.2 的 RenderPassMixin 同构。</p>
 */
@Mixin(RenderPass.class)
public abstract class SuperbiaRenderPassMixin {
    @Inject(method = "setPipeline", at = @At("HEAD"))
    private void superbia$setActivePipeline(RenderPipeline pipeline, CallbackInfo ci) {
        SuperbiaShaderUniforms.setActivePipeline(pipeline);
    }
}
