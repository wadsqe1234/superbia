package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageBayService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: bind an existing, owned, unbound channel to the drive array. */
public record BayBindChannelPayload(long blockPos, UUID channelId) implements CustomPacketPayload {
    public static final Type<BayBindChannelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bay_bind_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BayBindChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.blockPos());
                buf.writeUUID(payload.channelId());
            },
            buf -> new BayBindChannelPayload(buf.readLong(), buf.readUUID()));

    @Override
    public Type<BayBindChannelPayload> type() {
        return TYPE;
    }

    public static void handle(BayBindChannelPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageBayService.handleBindChannel(player, payload.blockPos(), payload.channelId());
            }
        });
    }
}
