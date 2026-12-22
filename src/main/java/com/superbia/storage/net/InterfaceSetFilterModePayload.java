package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: set the filter mode of the interface at {@code pos} (0 = blacklist, 1 = whitelist). */
public record InterfaceSetFilterModePayload(long pos, int filterMode) implements CustomPacketPayload {
    public static final Type<InterfaceSetFilterModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_set_filter_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetFilterModePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeVarInt(payload.filterMode());
            },
            buf -> new InterfaceSetFilterModePayload(buf.readLong(), buf.readVarInt()));

    @Override
    public Type<InterfaceSetFilterModePayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceSetFilterModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleSetFilterMode(player, payload.pos(), payload.filterMode());
            }
        });
    }
}
