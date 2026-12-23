package com.superbia;

import com.superbia.event.FixedMode;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client intent: toggle the player's own fixed mode. The server validates and changes state. */
public record FixedModeTogglePayload() implements CustomPacketPayload {
    public static final FixedModeTogglePayload INSTANCE = new FixedModeTogglePayload();

    public static final Type<FixedModeTogglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "fixed_mode_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FixedModeTogglePayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<FixedModeTogglePayload> type() {
        return TYPE;
    }

    public static void handle(FixedModeTogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && !player.isRemoved()) {
                boolean enabled = !FixedMode.isEnabled(player);
                FixedMode.setEnabled(player, enabled);
                player.displayClientMessage(Component.translatable(enabled
                        ? "message.superbia.fixed_mode.on"
                        : "message.superbia.fixed_mode.off"), true);
            }
        });
    }
}
