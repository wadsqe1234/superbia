package com.superbia.mixin;

import com.mojang.blaze3d.vertex.MeshData;
import com.superbia.client.SuperbiaShaderUniforms;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 记录“当前正在 draw 的 RenderType”：{@code RenderType.draw(MeshData)} 的 HEAD/TAIL。
 *
 * <p>同一管线族（例如 cosmic_armor）下不同 RenderType 的参数不同（useMask=0 的皮肤罩层 vs useMask=2 的逐遮罩盔甲/背翼），
 * 因此 {@link SuperbiaShaderUniforms#bindIfSuperbia} 优先按当前 RenderType 取提交阶段写入的切片，取不到才退回落该族最近一次写入。
 * 与 Re-Avaritia 26.1.2 的 RenderTypeMixin 同构。</p>
 */
@Mixin(RenderType.class)
public abstract class SuperbiaRenderTypeMixin {
    @Inject(method = "draw", at = @At("HEAD"))
    private void superbia$setActiveRenderType(MeshData mesh, CallbackInfo ci) {
        SuperbiaShaderUniforms.setActiveRenderType((RenderType) (Object) this);
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void superbia$clearActiveRenderType(MeshData mesh, CallbackInfo ci) {
        SuperbiaShaderUniforms.clearActiveRenderType((RenderType) (Object) this);
    }
}
