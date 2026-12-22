package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageTerminalService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: request the list of channels visible to the player. {@code requestId} is echoed back. */
public record StorageChannelListRequestPayload(int requestId) implements CustomPacketPayload {
    public static final Type<StorageChannelListRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_channel_list_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageChannelListRequestPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.requestId()),
            buf -> new StorageChannelListRequestPayload(buf.readVarInt()));

    @Override
    public Type<StorageChannelListRequestPayload> type() {
        return TYPE;
    }

    public static void handle(StorageChannelListRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleChannelListRequest(player, payload.requestId());
            }
        });
    }
}
