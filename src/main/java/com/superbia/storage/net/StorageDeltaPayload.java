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

/**
 * S2C: incremental change. {@code revision} is always {@code baseRevision + 1}; the client applies
 * the packet only when {@code baseRevision} equals its local revision.
 */
public record StorageDeltaPayload(int subscriptionId, long baseRevision, long revision, List<DeltaEntry> deltas)
        implements CustomPacketPayload {
    public static final Type<StorageDeltaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_delta"));

    public StorageDeltaPayload {
        deltas = List.copyOf(deltas);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageDeltaPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.subscriptionId());
                buf.writeVarLong(payload.baseRevision());
                buf.writeVarLong(payload.revision());
                buf.writeVarInt(payload.deltas().size());
                for (DeltaEntry entry : payload.deltas()) {
                    DeltaEntry.STREAM_CODEC.encode(buf, entry);
                }
            },
            buf -> {
                int subscriptionId = buf.readVarInt();
                long baseRevision = buf.readVarLong();
                long revision = buf.readVarLong();
                int count = buf.readVarInt();
                if (count < 0 || count > StorageCodecs.MAX_ENTRIES_PER_PACKET) {
                    throw new DecoderException("Bad delta batch size: " + count);
                }
                List<DeltaEntry> list = new ArrayList<>(Math.min(count, 16));
                for (int i = 0; i < count; i++) {
                    list.add(DeltaEntry.STREAM_CODEC.decode(buf));
                }
                return new StorageDeltaPayload(subscriptionId, baseRevision, revision, list);
            });

    @Override
    public Type<StorageDeltaPayload> type() {
        return TYPE;
    }

    public static void handle(StorageDeltaPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onDelta(payload));
    }
}
