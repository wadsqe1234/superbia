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

/** Server -> client detonation notice; handled by {@code NukeClientEffects.onDetonate} on the client thread. */
public record NukeDetonatePayload(double x, double y, double z, long seed) implements CustomPacketPayload {
    public static final Type<NukeDetonatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "nuke_detonate"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NukeDetonatePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeDouble(payload.x());
                buf.writeDouble(payload.y());
                buf.writeDouble(payload.z());
                buf.writeLong(payload.seed());
            },
            buf -> new NukeDetonatePayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readLong()));

    @Override
    public Type<NukeDetonatePayload> type() {
        return TYPE;
    }

    public static void sendToObservers(ServerLevel level, double x, double y, double z, long seed) {
        double limit = (double) NukeConstants.OBSERVE_RADIUS * NukeConstants.OBSERVE_RADIUS;
        NukeDetonatePayload payload = new NukeDetonatePayload(x, y, z, seed);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= limit) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    public static void handle(NukeDetonatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.NukeClientEffects.onDetonate(payload));
    }
}
