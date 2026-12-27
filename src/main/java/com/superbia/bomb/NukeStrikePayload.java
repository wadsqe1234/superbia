package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> client falling-strike warning; handled by {@code NukeClientEffects.onStrike} on the client thread. */
public record NukeStrikePayload(Identifier dimension, double x, double y, double z, int fuseTicks)
        implements CustomPacketPayload {
    public static final Type<NukeStrikePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "nuke_strike"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NukeStrikePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUtf(payload.dimension().toString());
                buf.writeDouble(payload.x());
                buf.writeDouble(payload.y());
                buf.writeDouble(payload.z());
                buf.writeVarInt(payload.fuseTicks());
            },
            buf -> new NukeStrikePayload(Identifier.parse(buf.readUtf()),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt()));

    @Override
    public Type<NukeStrikePayload> type() {
        return TYPE;
    }

    public static void sendToLevel(ServerLevel level, double x, double y, double z, int fuseTicks) {
        Identifier dim = level.dimension().identifier();
        NukeStrikePayload payload = new NukeStrikePayload(dim, x, y, z, fuseTicks);
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static void handle(NukeStrikePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.NukeClientEffects.onStrike(payload));
    }
}
