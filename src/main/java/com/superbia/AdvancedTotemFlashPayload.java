package com.superbia;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server-to-trigger-only marker so the next vanilla totem HUD activation shows Superbia's totem icon. */
public record AdvancedTotemFlashPayload() implements CustomPacketPayload {
    public static final AdvancedTotemFlashPayload INSTANCE = new AdvancedTotemFlashPayload();
    public static final Type<AdvancedTotemFlashPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "advanced_totem_flash"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdvancedTotemFlashPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<AdvancedTotemFlashPayload> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, INSTANCE);
    }

    public static void handle(AdvancedTotemFlashPayload payload, IPayloadContext context) {
        // Set immediately while handling the ordered packet, before the following entity event 35.
        com.superbia.client.TotemActivationState.markAdvancedTotem();
    }
}
