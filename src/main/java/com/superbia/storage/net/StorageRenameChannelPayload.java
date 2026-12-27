package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S (owner only): rename a channel. Name is bounded to 128 UTF-8 bytes on the wire. */
public record StorageRenameChannelPayload(UUID channelId, String name) implements CustomPacketPayload {
    public static final Type<StorageRenameChannelPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_rename_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageRenameChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                StorageCodecs.writeBoundedString(buf, payload.name(), StorageLimits.MAX_NAME_BYTES);
            },
            buf -> new StorageRenameChannelPayload(buf.readUUID(), buf.readUtf(StorageLimits.MAX_NAME_BYTES)));

    @Override
    public Type<StorageRenameChannelPayload> type() {
        return TYPE;
    }

}
