package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: deposit the cursor stack (or a single item when {@code single}) into the channel. */
public record StorageDepositPayload(UUID channelId, boolean single) implements CustomPacketPayload {
    public static final Type<StorageDepositPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageDepositPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeBoolean(payload.single());
            },
            buf -> new StorageDepositPayload(buf.readUUID(), buf.readBoolean()));

    @Override
    public Type<StorageDepositPayload> type() {
        return TYPE;
    }

}
