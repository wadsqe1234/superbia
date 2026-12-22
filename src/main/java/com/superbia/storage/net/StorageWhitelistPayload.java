package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** S2C: full whitelist snapshot, sent only to the owner. */
public record StorageWhitelistPayload(UUID channelId, List<WhitelistEntry> entries) implements CustomPacketPayload {
    public static final Type<StorageWhitelistPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_whitelist"));

    public StorageWhitelistPayload {
        entries = List.copyOf(entries);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageWhitelistPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeVarInt(payload.entries().size());
                for (WhitelistEntry entry : payload.entries()) {
                    buf.writeUUID(entry.id());
                    buf.writeUtf(entry.name(), StorageCodecs.MAX_PLAYER_NAME_BYTES);
                }
            },
            buf -> {
                UUID channelId = buf.readUUID();
                int count = buf.readVarInt();
                if (count < 0 || count > StorageLimits.MAX_WHITELIST) {
                    throw new DecoderException("Bad whitelist size: " + count);
                }
                List<WhitelistEntry> list = new ArrayList<>(Math.min(count, 16));
                for (int i = 0; i < count; i++) {
                    list.add(new WhitelistEntry(buf.readUUID(), buf.readUtf(StorageCodecs.MAX_PLAYER_NAME_BYTES)));
                }
                return new StorageWhitelistPayload(channelId, list);
            });

    @Override
    public Type<StorageWhitelistPayload> type() {
        return TYPE;
    }

    public static void handle(StorageWhitelistPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onWhitelist(payload));
    }
}
