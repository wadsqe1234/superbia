package com.superbia.mixin;

import com.superbia.DarkMatterTridentSync;
import com.superbia.ModItems;
import com.superbia.client.DarkMatterVanillaRenderer;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 飞行中的人造暗物质三叉戟（原版 {@link ThrownTrident} 实体）也使用暗紫色 3D 模型贴图。
 * 只改贴图选择，其余渲染流程（姿态、附魔光效、拾取物品）保持原版。
 */
@Mixin(ThrownTridentRenderer.class)
public abstract class MixinThrownTridentRenderer {

    @Inject(method = "getTextureLocation(Lnet/minecraft/world/entity/projectile/ThrownTrident;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void superbia$darkMatterTridentTexture(ThrownTrident trident,
                                                   CallbackInfoReturnable<ResourceLocation> cir) {
        // 客户端：读同步布尔标记（pickupItemStack 不会同步到客户端）；服务端/其它情况再兜底看物品栈
        if (DarkMatterTridentSync.isArtificialDarkMatter(trident)
                || trident.getWeaponItem().is(ModItems.ARTIFICIAL_DARK_MATTER_TRIDENT.get())) {
            cir.setReturnValue(DarkMatterVanillaRenderer.DM_TRIDENT_TEXTURE);
        }
    }
}
