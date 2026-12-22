package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageInterfaceService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: add an item to the interface filter by its registry name, e.g. {@code minecraft:diamond}. */
public record InterfaceFilterAddNamePayload(long pos, String registryName) implements CustomPacketPayload {
    public static final int MAX_NAME_LENGTH = 128;
    public static final Type<InterfaceFilterAddNamePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "interface_filter_add_name"));

    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceFilterAddNamePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.pos());
                buf.writeUtf(payload.registryName(), MAX_NAME_LENGTH);
            },
            buf -> new InterfaceFilterAddNamePayload(buf.readLong(), buf.readUtf(MAX_NAME_LENGTH)));

    @Override
    public Type<InterfaceFilterAddNamePayload> type() {
        return TYPE;
    }

    public static void handle(InterfaceFilterAddNamePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageInterfaceService.handleFilterAddByName(player, payload.pos(), payload.registryName());
            }
        });
    }
}
