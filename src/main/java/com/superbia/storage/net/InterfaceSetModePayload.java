package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: set the transfer mode of the interface at {@code pos} (0 = insert, 1 = extract). */
public record InterfaceSetModePayload(long pos, int mode) implements CustomPacketPayload {
    public static final Type<InterfaceSetModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_set_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetModePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeVarInt(payload.mode());
            },
            buf -> new InterfaceSetModePayload(buf.readLong(), buf.readVarInt()));

    @Override
    public Type<InterfaceSetModePayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceSetModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleSetMode(player, payload.pos(), payload.mode());
            }
        });
    }
}
