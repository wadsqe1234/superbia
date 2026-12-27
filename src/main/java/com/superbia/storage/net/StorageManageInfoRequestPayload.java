package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: owner asks for fresh metadata and whitelist to manage a channel from the channel list. */
public record StorageManageInfoRequestPayload(UUID channelId) implements CustomPacketPayload {
    public static final Type<StorageManageInfoRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_manage_info_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageManageInfoRequestPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUUID(payload.channelId()),
            buf -> new StorageManageInfoRequestPayload(buf.readUUID()));

    @Override
    public Type<StorageManageInfoRequestPayload> type() {
        return TYPE;
    }

}
