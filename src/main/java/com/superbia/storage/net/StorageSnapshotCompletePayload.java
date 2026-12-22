package com.superbia.storage.net;

import com.superbia.Superbia;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: the snapshot is complete; after this packet deltas with consecutive revisions follow. */
public record StorageSnapshotCompletePayload(int subscriptionId, int totalEntries, long revision)
        implements CustomPacketPayload {
    public static final Type<StorageSnapshotCompletePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_snapshot_complete"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageSnapshotCompletePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.subscriptionId());
                buf.writeVarInt(payload.totalEntries());
                buf.writeVarLong(payload.revision());
            },
            buf -> {
                int subscriptionId = buf.readVarInt();
                int totalEntries = buf.readVarInt();
                long revision = buf.readVarLong();
                if (totalEntries < 0) {
                    throw new DecoderException("Negative snapshot entry count: " + totalEntries);
                }
                return new StorageSnapshotCompletePayload(subscriptionId, totalEntries, revision);
            });

    @Override
    public Type<StorageSnapshotCompletePayload> type() {
        return TYPE;
    }

    public static void handle(StorageSnapshotCompletePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onComplete(payload));
    }
}
