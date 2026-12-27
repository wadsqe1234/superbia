package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: subscribe to (open) a channel for streaming sync. Replaces any previous subscription. */
public record StorageSubscribePayload(UUID channelId) implements CustomPacketPayload {
    public static final Type<StorageSubscribePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_subscribe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageSubscribePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUUID(payload.channelId()),
            buf -> new StorageSubscribePayload(buf.readUUID()));

    @Override
    public Type<StorageSubscribePayload> type() {
        return TYPE;
    }

}
