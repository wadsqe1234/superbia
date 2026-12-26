package com.superbia.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * 客户端本地玩家的血量钳制判定（只在客户端被调用）。
 *
 * <p>放在这个类里是为了让 {@code MixinLocalHealthClamp} 能登记在**通用** mixin 段
 * （通用段对 {@code LivingEntity#setHealth} 的注入在正式环境里更可靠），
 * 而下面这些客户端类型的引用只在真正需要时才会被解析。</p>
 */
public final class ClientHealthGuard {
    private ClientHealthGuard() {}

    /** 该实体是否是"穿齐傲慢盔甲的本地玩家"——是的话，客户端不接受把它写成 0 血量。 */
    public static boolean shouldClamp(Object entity) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer local = mc.player;
        if (local == null || local != entity) {
            return false;                 // 只处理本地玩家
        }
        if (ClientArmorCheck.serverHealthUpdate) {
            return false;                 // 服务端血量包是权威值，原样生效
        }
        return ClientArmorCheck.wearsFullSet(local);
    }
}
