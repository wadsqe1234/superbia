package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: add a canonical copy of the server-side carried stack to the interface filter list. */
public record InterfaceFilterAddPayload(long pos) implements CustomPacketPayload {
    public static final Type<InterfaceFilterAddPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_filter_add"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceFilterAddPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeLong(payload.pos()),
            buf -> new InterfaceFilterAddPayload(buf.readLong()));

    @Override
    public Type<InterfaceFilterAddPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceFilterAddPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleFilterAdd(player, payload.pos());
            }
        });
    }
}
