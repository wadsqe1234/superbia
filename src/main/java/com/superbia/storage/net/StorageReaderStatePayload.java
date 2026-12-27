package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * S2C: state of the reader menu. A non-null channel id means the reader is bound and the client
 * shows bound mode; {@code null} means the binding was removed and the channel list is shown again.
 */
public record StorageReaderStatePayload(UUID channelId, String channelName) implements CustomPacketPayload {
    public StorageReaderStatePayload {
        if (channelId == null || channelName == null) {
            channelName = channelId == null ? "" : channelName == null ? "" : channelName;
        }
    }

    public static final Type<StorageReaderStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_reader_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageReaderStatePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                if (payload.channelId() == null) {
                    buf.writeBoolean(false);
                    return;
                }
                buf.writeBoolean(true);
                buf.writeUUID(payload.channelId());
                buf.writeUtf(payload.channelName(), StorageLimits.MAX_NAME_BYTES);
            },
            buf -> {
                if (!buf.readBoolean()) {
                    return new StorageReaderStatePayload(null, "");
                }
                UUID channelId = buf.readUUID();
                String channelName = buf.readUtf(StorageLimits.MAX_NAME_BYTES);
                return new StorageReaderStatePayload(channelId, channelName);
            });

    @Override
    public Type<StorageReaderStatePayload> type() {
        return TYPE;
    }

}
