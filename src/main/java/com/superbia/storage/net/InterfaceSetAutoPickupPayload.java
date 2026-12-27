package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: enable/disable automatic item-entity pickup for the interface at {@code pos}. */
public record InterfaceSetAutoPickupPayload(long pos, boolean enabled) implements CustomPacketPayload {
    public static final Type<InterfaceSetAutoPickupPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "interface_set_auto_pickup"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetAutoPickupPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeBoolean(payload.enabled());
            },
            buf -> new InterfaceSetAutoPickupPayload(buf.readLong(), buf.readBoolean()));

    @Override
    public Type<InterfaceSetAutoPickupPayload> type() {
        return TYPE;
    }

}
