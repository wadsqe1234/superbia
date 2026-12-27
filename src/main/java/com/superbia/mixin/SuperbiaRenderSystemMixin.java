package com.superbia.mixin;

import com.mojang.blaze3d.TracyFrameCapture;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.superbia.client.SuperbiaShaderUniforms;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 目标 26.1.2 的自定义着色器 uniform 通道（与 Re-Avaritia 26.1.2 的 RenderSystemMixin 同构）：
 * <ul>
 *   <li>{@code bindDefaultUniforms} TAIL：{@code RenderType.draw} 在 setPipeline 之后调用它绑定 Projection/Fog/Globals/Lighting；
 *       本注入在同一时机把 {@code SuperbiaParams} UBO 切片绑到 RenderPass 上；</li>
 *   <li>{@code flipFrame} TAIL：一帧呈现完毕，清空本帧的切片映射并轮转 {@code DynamicUniformStorage} 的环形缓冲。</li>
 * </ul>
 */
@Mixin(RenderSystem.class)
public abstract class SuperbiaRenderSystemMixin {
    @Inject(method = "bindDefaultUniforms", at = @At("TAIL"))
    private static void superbia$bindUniforms(RenderPass renderPass, CallbackInfo ci) {
        SuperbiaShaderUniforms.bindIfSuperbia(renderPass);
    }

    @Inject(method = "flipFrame", at = @At("TAIL"))
    private static void superbia$endFrame(@Nullable TracyFrameCapture tracyFrameCapture, CallbackInfo ci) {
        SuperbiaShaderUniforms.endFrame();
    }
}
