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

/** Server -> client damage-pulses-finished notice; handled by {@code NukeClientEffects.onDamageEnd} on the client thread. */
public record NukeDamageEndPayload(double x, double y, double z) implements CustomPacketPayload {
    public static final Type<NukeDamageEndPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "nuke_damage_end"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NukeDamageEndPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeDouble(payload.x());
                buf.writeDouble(payload.y());
                buf.writeDouble(payload.z());
            },
            buf -> new NukeDamageEndPayload(buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<NukeDamageEndPayload> type() {
        return TYPE;
    }

    public static void sendToObservers(ServerLevel level, double x, double y, double z) {
        double limit = (double) NukeConstants.OBSERVE_RADIUS * NukeConstants.OBSERVE_RADIUS;
        NukeDamageEndPayload payload = new NukeDamageEndPayload(x, y, z);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= limit) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    public static void handle(NukeDamageEndPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.NukeClientEffects.onDamageEnd(payload));
    }
}
