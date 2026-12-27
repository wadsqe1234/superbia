package com.superbia.guide;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server-to-client request to open the private intelligence terminal screen. */
public record OpenTerminalPayload() implements CustomPacketPayload {
    public static final OpenTerminalPayload INSTANCE = new OpenTerminalPayload();

    public static final Type<OpenTerminalPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "open_terminal"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenTerminalPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<OpenTerminalPayload> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, INSTANCE);
    }

    public static void handle(OpenTerminalPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.terminal.TerminalScreen.open());
    }
}
