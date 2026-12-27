package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: set the auto-pickup cube radius (0..5, side length 1..11) around the interface at {@code pos}. */
public record InterfaceSetPickupRadiusPayload(long pos, int radius) implements CustomPacketPayload {
    public static final Type<InterfaceSetPickupRadiusPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "interface_set_pickup_radius"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetPickupRadiusPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeVarInt(payload.radius());
            },
            buf -> new InterfaceSetPickupRadiusPayload(buf.readLong(), buf.readVarInt()));

    @Override
    public Type<InterfaceSetPickupRadiusPayload> type() {
        return TYPE;
    }

}
