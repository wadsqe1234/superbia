package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: create a new private channel at a drive array's bay and bind it to that array. */
public record BayCreateChannelPayload(long blockPos, String name) implements CustomPacketPayload {
    public static final Type<BayCreateChannelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bay_create_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BayCreateChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.blockPos());
                StorageCodecs.writeBoundedString(buf, payload.name(), StorageLimits.MAX_NAME_BYTES);
            },
            buf -> new BayCreateChannelPayload(buf.readLong(), buf.readUtf(StorageLimits.MAX_NAME_BYTES)));

    @Override
    public Type<BayCreateChannelPayload> type() {
        return TYPE;
    }

    public static void handle(BayCreateChannelPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageBayService.handleCreateChannel(player, payload.blockPos(), payload.name());
            }
        });
    }
}
