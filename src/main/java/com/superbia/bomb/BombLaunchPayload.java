package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> server launch request. Target codec migrated; handler stays staged until launch service is active. */
public record BombLaunchPayload(int x, int z, boolean destroyBlocks) implements CustomPacketPayload {
    public static final int MAX_COORD = 30_000_000;
    public static final Type<BombLaunchPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Superbia.MODID, "bomb_launch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BombLaunchPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeInt(payload.x());
                buf.writeInt(payload.z());
                buf.writeBoolean(payload.destroyBlocks());
            },
            buf -> new BombLaunchPayload(buf.readInt(), buf.readInt(), buf.readBoolean()));

    @Override
    public Type<BombLaunchPayload> type() {
        return TYPE;
    }

    public static void handle(BombLaunchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                BombLaunchService.launch(player, payload.x(), payload.z(), payload.destroyBlocks());
            }
        });
    }
}
