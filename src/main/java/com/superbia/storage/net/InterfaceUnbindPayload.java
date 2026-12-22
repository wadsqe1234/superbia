package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: clear the channel binding of the interface at {@code pos}. */
public record InterfaceUnbindPayload(long pos) implements CustomPacketPayload {
    public static final Type<InterfaceUnbindPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_unbind"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceUnbindPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeLong(payload.pos()),
            buf -> new InterfaceUnbindPayload(buf.readLong()));

    @Override
    public Type<InterfaceUnbindPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceUnbindPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleUnbind(player, payload.pos());
            }
        });
    }
}
