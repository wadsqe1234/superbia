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

/** C2S: leave the currently viewed channel (back to the channel list). */
public record StorageUnsubscribePayload(UUID channelId) implements CustomPacketPayload {
    public static final Type<StorageUnsubscribePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_unsubscribe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageUnsubscribePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUUID(payload.channelId()),
            buf -> new StorageUnsubscribePayload(buf.readUUID()));

    @Override
    public Type<StorageUnsubscribePayload> type() {
        return TYPE;
    }

    public static void handle(StorageUnsubscribePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleUnsubscribe(player, payload.channelId());
            }
        });
    }
}
