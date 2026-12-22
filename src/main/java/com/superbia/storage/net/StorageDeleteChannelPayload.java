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

/** C2S (owner only): delete a channel. Bound arrays become unbound; their drives stay in place. */
public record StorageDeleteChannelPayload(UUID channelId) implements CustomPacketPayload {
    public static final Type<StorageDeleteChannelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_delete_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageDeleteChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUUID(payload.channelId()),
            buf -> new StorageDeleteChannelPayload(buf.readUUID()));

    @Override
    public Type<StorageDeleteChannelPayload> type() {
        return TYPE;
    }

    public static void handle(StorageDeleteChannelPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleDeleteChannel(player, payload.channelId());
            }
        });
    }
}
