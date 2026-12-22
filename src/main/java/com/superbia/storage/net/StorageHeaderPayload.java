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
 * S2C: first packet of a (new) subscription. Resets the client view for {@code channelId};
 * {@code revision} is the snapshot anchor and {@code typeCount}/{@code totalCount} are the frozen
 * snapshot's authoritative values.
 */
public record StorageHeaderPayload(
        int subscriptionId,
        UUID channelId,
        String name,
        UUID ownerId,
        String ownerName,
        boolean publicAccess,
        boolean canManage,
        int installedDrives,
        int typeCapacity,
        int typeCount,
        long totalCount,
        long revision) implements CustomPacketPayload {
    public static final Type<StorageHeaderPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_header"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageHeaderPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.subscriptionId());
                buf.writeUUID(payload.channelId());
                buf.writeUtf(payload.name(), StorageLimits.MAX_NAME_BYTES);
                buf.writeUUID(payload.ownerId());
                buf.writeUtf(payload.ownerName(), StorageCodecs.MAX_PLAYER_NAME_BYTES);
                buf.writeBoolean(payload.publicAccess());
                buf.writeBoolean(payload.canManage());
                buf.writeVarInt(payload.installedDrives());
                buf.writeVarInt(payload.typeCapacity());
                buf.writeVarInt(payload.typeCount());
                buf.writeVarLong(payload.totalCount());
                buf.writeVarLong(payload.revision());
            },
            buf -> new StorageHeaderPayload(
                    buf.readVarInt(),
                    buf.readUUID(),
                    buf.readUtf(StorageLimits.MAX_NAME_BYTES),
                    buf.readUUID(),
                    buf.readUtf(StorageCodecs.MAX_PLAYER_NAME_BYTES),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarLong(),
                    buf.readVarLong()));

    @Override
    public Type<StorageHeaderPayload> type() {
        return TYPE;
    }

    public static void handle(StorageHeaderPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onHeader(payload));
    }
}
