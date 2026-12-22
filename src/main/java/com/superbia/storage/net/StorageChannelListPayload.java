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

/** S2C: answer to {@link StorageChannelListRequestPayload}; {@code requestId} is echoed back. */
public record StorageChannelListPayload(int requestId, List<ChannelSummary> channels) implements CustomPacketPayload {
    public static final Type<StorageChannelListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_channel_list"));

    public StorageChannelListPayload {
        channels = List.copyOf(channels);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageChannelListPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.requestId());
                buf.writeVarInt(payload.channels().size());
                for (ChannelSummary summary : payload.channels()) {
                    StorageCodecs.writeChannelSummary(buf, summary);
                }
            },
            buf -> {
                int requestId = buf.readVarInt();
                int count = buf.readVarInt();
                if (count < 0 || count > StorageCodecs.MAX_CHANNEL_SUMMARIES) {
                    throw new DecoderException("Bad channel list size: " + count);
                }
                List<ChannelSummary> list = new ArrayList<>(Math.min(count, 64));
                for (int i = 0; i < count; i++) {
                    list.add(StorageCodecs.readChannelSummary(buf));
                }
                return new StorageChannelListPayload(requestId, list);
            });

    @Override
    public Type<StorageChannelListPayload> type() {
        return TYPE;
    }

    public static void handle(StorageChannelListPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onChannelList(payload));
    }
}
