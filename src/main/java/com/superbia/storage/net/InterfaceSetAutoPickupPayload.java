package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: enable/disable automatic item-entity pickup for the interface at {@code pos}. */
public record InterfaceSetAutoPickupPayload(long pos, boolean enabled) implements CustomPacketPayload {
    public static final Type<InterfaceSetAutoPickupPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_set_auto_pickup"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceSetAutoPickupPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeBoolean(payload.enabled());
            },
            buf -> new InterfaceSetAutoPickupPayload(buf.readLong(), buf.readBoolean()));

    @Override
    public Type<InterfaceSetAutoPickupPayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceSetAutoPickupPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleSetAutoPickup(player, payload.pos(), payload.enabled());
            }
        });
    }
}
