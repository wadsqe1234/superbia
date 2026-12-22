package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: set the auto-pickup cube radius (0..5, side length 1..11) around the interface at {@code pos}. */
public record InterfaceSetPickupRadiusPayload(long pos, int radius) implements CustomPacketPayload {
    public static final Type<InterfaceSetPickupRadiusPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_set_pickup_radius"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetPickupRadiusPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeVarInt(payload.radius());
            },
            buf -> new InterfaceSetPickupRadiusPayload(buf.readLong(), buf.readVarInt()));

    @Override
    public Type<InterfaceSetPickupRadiusPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceSetPickupRadiusPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleSetPickupRadius(player, payload.pos(), payload.radius());
            }
        });
    }
}
