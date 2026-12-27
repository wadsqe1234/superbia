package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: take up to {@code amount} items of {@code typeId} from the channel onto the cursor. */
public record StorageExtractPayload(UUID channelId, int typeId, int amount) implements CustomPacketPayload {
    public static final Type<StorageExtractPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_extract"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageExtractPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeVarInt(payload.typeId());
                buf.writeVarInt(payload.amount());
            },
            buf -> new StorageExtractPayload(buf.readUUID(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<StorageExtractPayload> type() {
        return TYPE;
    }

}
