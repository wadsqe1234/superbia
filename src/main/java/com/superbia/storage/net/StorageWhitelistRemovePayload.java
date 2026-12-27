package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S (owner only): remove a player from the whitelist. */
public record StorageWhitelistRemovePayload(UUID channelId, UUID targetUuid) implements CustomPacketPayload {
    public static final Type<StorageWhitelistRemovePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_whitelist_remove"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageWhitelistRemovePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeUUID(payload.targetUuid());
            },
            buf -> new StorageWhitelistRemovePayload(buf.readUUID(), buf.readUUID()));

    @Override
    public Type<StorageWhitelistRemovePayload> type() {
        return TYPE;
    }

}
