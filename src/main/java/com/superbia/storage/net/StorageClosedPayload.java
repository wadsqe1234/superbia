package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** S2C: the current subscription ended; {@code reason} is a {@link ClosedReason} ordinal. */
public record StorageClosedPayload(UUID channelId, int reason) implements CustomPacketPayload {
    public static final Type<StorageClosedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_closed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageClosedPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeVarInt(payload.reason());
            },
            buf -> new StorageClosedPayload(buf.readUUID(), buf.readVarInt()));

    @Override
    public Type<StorageClosedPayload> type() {
        return TYPE;
    }

    public static void handle(StorageClosedPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onClosed(payload));
    }
}
