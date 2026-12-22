package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageBayService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S (owner only): unbind the channel from the drive array; drives stay installed. */
public record BayUnbindChannelPayload(long blockPos) implements CustomPacketPayload {
    public static final Type<BayUnbindChannelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "bay_unbind_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BayUnbindChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeLong(payload.blockPos()),
            buf -> new BayUnbindChannelPayload(buf.readLong()));

    @Override
    public Type<BayUnbindChannelPayload> type() {
        return TYPE;
    }

    public static void handle(BayUnbindChannelPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageBayService.handleUnbindChannel(player, payload.blockPos());
            }
        });
    }
}
