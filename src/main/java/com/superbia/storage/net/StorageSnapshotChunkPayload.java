package com.superbia.storage.net;

import com.superbia.Superbia;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/** S2C: one snapshot chunk. Sequences start at 0 and increase by one per chunk of a subscription. */
public record StorageSnapshotChunkPayload(int subscriptionId, int sequence, List<TypeEntry> entries)
        implements CustomPacketPayload {
    public static final Type<StorageSnapshotChunkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_snapshot_chunk"));

    public StorageSnapshotChunkPayload {
        entries = List.copyOf(entries);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageSnapshotChunkPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.subscriptionId());
                buf.writeVarInt(payload.sequence());
                buf.writeVarInt(payload.entries().size());
                for (TypeEntry entry : payload.entries()) {
                    TypeEntry.STREAM_CODEC.encode(buf, entry);
                }
            },
            buf -> {
                int subscriptionId = buf.readVarInt();
                int sequence = buf.readVarInt();
                int count = buf.readVarInt();
                if (count < 0 || count > StorageCodecs.MAX_ENTRIES_PER_PACKET) {
                    throw new DecoderException("Bad snapshot chunk size: " + count);
                }
                List<TypeEntry> list = new ArrayList<>(Math.min(count, 16));
                for (int i = 0; i < count; i++) {
                    list.add(TypeEntry.STREAM_CODEC.decode(buf));
                }
                return new StorageSnapshotChunkPayload(subscriptionId, sequence, list);
            });

    @Override
    public Type<StorageSnapshotChunkPayload> type() {
        return TYPE;
    }

    public static void handle(StorageSnapshotChunkPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onChunk(payload));
    }
}
