package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * S2C: channel metadata changed (rename, mode switch, bind/unbind, installed drive count). Sent
 * immediately to subscribers and not part of the revision sequence.
 */
public record StorageChannelMetaPayload(
        UUID channelId,
        String name,
        String ownerName,
        boolean publicAccess,
        int installedDrives,
        int typeCapacity) implements CustomPacketPayload {
    public static final Type<StorageChannelMetaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_channel_meta"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageChannelMetaPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeUtf(payload.name(), StorageLimits.MAX_NAME_BYTES);
                buf.writeUtf(payload.ownerName(), StorageCodecs.MAX_PLAYER_NAME_BYTES);
                buf.writeBoolean(payload.publicAccess());
                buf.writeVarInt(payload.installedDrives());
                buf.writeVarInt(payload.typeCapacity());
            },
            buf -> new StorageChannelMetaPayload(
                    buf.readUUID(),
                    buf.readUtf(StorageLimits.MAX_NAME_BYTES),
                    buf.readUtf(StorageCodecs.MAX_PLAYER_NAME_BYTES),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt()));

    @Override
    public Type<StorageChannelMetaPayload> type() {
        return TYPE;
    }

    public static void handle(StorageChannelMetaPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onMeta(payload));
    }
}
