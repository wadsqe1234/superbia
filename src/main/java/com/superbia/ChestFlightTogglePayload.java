package com.superbia;

import com.superbia.event.ArmorAbilities;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-selected chestplate flight state. Independent from vanilla abilities toggle success. */
public record ChestFlightTogglePayload(boolean flying) implements CustomPacketPayload {
    public static final Type<ChestFlightTogglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "chest_flight_toggle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChestFlightTogglePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, ChestFlightTogglePayload::flying,
                    ChestFlightTogglePayload::new);

    @Override
    public Type<ChestFlightTogglePayload> type() {
        return TYPE;
    }

    public static void handle(ChestFlightTogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && !player.isSpectator()
                    && ArmorAbilities.isWearingSuperbiaChestplate(player)) {
                player.setData(ModAttachments.CHEST_FLIGHT_ACTIVE.get(), payload.flying());
            }
        });
    }
}
