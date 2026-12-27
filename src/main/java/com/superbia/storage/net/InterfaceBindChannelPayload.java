package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: bind an accessible channel to the interface at {@code pos}. */
public record InterfaceBindChannelPayload(long pos, UUID channelId) implements CustomPacketPayload {
    public static final Type<InterfaceBindChannelPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "interface_bind_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceBindChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeUUID(payload.channelId());
            },
            buf -> new InterfaceBindChannelPayload(buf.readLong(), buf.readUUID()));

    @Override
    public Type<InterfaceBindChannelPayload> type() {
        return TYPE;
    }

}
