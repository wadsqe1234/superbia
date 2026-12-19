package com.superbia;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端（仅发给触发者本人）：告知“紧接着的 35 号实体事件（图腾触发）来自改良型不死图腾”。
 *
 * <p>原版 {@code ClientPacketListener.handleEntityEvent} 收到 35 号事件时只会去背包里找
 * {@code Items.TOTEM_OF_UNDYING}，找不到就显示原版不死图腾。改良型不死图腾是新物品，
 * 所以 HUD 动画一直显示原版图标。这个空载荷在广播 35 号事件之前发给玩家，
 * 客户端 {@code TotemActivationState} 记下标记，{@code MixinGameRenderer} 在
 * {@code GameRenderer.displayItemActivation} 时把动画图标换成改良型不死图腾。</p>
 */
public record AdvancedTotemFlashPayload() implements CustomPacketPayload {
    public static final AdvancedTotemFlashPayload INSTANCE = new AdvancedTotemFlashPayload();

    public static final Type<AdvancedTotemFlashPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "advanced_totem_flash"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AdvancedTotemFlashPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<AdvancedTotemFlashPayload> type() {
        return TYPE;
    }

    /** 服务端调用：只通知触发的这名玩家。 */
    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, INSTANCE);
    }

    public static void handle(AdvancedTotemFlashPayload payload, IPayloadContext context) {
        // 只写一个带过期时间的静态标记，直接在收包时设置，保证先于之后到达的 35 号实体事件生效。
        com.superbia.client.TotemActivationState.markAdvancedTotem();
    }
}
