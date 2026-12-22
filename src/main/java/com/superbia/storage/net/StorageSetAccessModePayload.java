package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageTerminalService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S (owner only): switch a channel between private and public. The whitelist is always kept. */
public record StorageSetAccessModePayload(UUID channelId, boolean publicAccess) implements CustomPacketPayload {
    public static final Type<StorageSetAccessModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_set_access_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageSetAccessModePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeBoolean(payload.publicAccess());
            },
            buf -> new StorageSetAccessModePayload(buf.readUUID(), buf.readBoolean()));

    @Override
    public Type<StorageSetAccessModePayload> type() {
        return TYPE;
    }

    public static void handle(StorageSetAccessModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleSetAccessMode(player, payload.channelId(), payload.publicAccess());
            }
        });
    }
}
