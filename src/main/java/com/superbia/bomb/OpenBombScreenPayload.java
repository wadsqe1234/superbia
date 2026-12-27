package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> client open-screen/config notice; handled by {@link com.superbia.client.BombLaunchScreen#open(boolean)}. */
public record OpenBombScreenPayload(boolean blockDestructionAllowed) implements CustomPacketPayload {
    public static final Type<OpenBombScreenPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "open_bomb_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenBombScreenPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBoolean(payload.blockDestructionAllowed()),
            buf -> new OpenBombScreenPayload(buf.readBoolean()));

    @Override
    public Type<OpenBombScreenPayload> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player, boolean allowed) {
        PacketDistributor.sendToPlayer(player, new OpenBombScreenPayload(allowed));
    }

    public static void handle(OpenBombScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.BombLaunchScreen.open(payload.blockDestructionAllowed()));
    }
}
