package com.superbia.client;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * 人造暗物质三叉戟 / 护盾的客户端扩展：只替换为“委托原版 BEWLR 的自定义渲染器”。
 * 仅这两个占位物品使用 builtin/entity 模型，其它物品仍走默认渲染。
 */
public final class DarkMatterItemExtensions implements IClientItemExtensions {
    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        return DarkMatterVanillaRenderer.getInstance();
    }
}
