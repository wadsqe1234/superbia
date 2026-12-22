package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: bind an accessible channel to the interface at {@code pos}. */
public record InterfaceBindChannelPayload(long pos, UUID channelId) implements CustomPacketPayload {
    public static final Type<InterfaceBindChannelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_bind_channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceBindChannelPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeUUID(payload.channelId());
            },
            buf -> new InterfaceBindChannelPayload(buf.readLong(), buf.readUUID()));

    @Override
    public Type<InterfaceBindChannelPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceBindChannelPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleBind(player, payload.pos(), payload.channelId());
            }
        });
    }
}
