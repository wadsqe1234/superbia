package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageTerminalService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S: deposit the cursor stack (or a single item when {@code single}) into the channel. */
public record StorageDepositPayload(UUID channelId, boolean single) implements CustomPacketPayload {
    public static final Type<StorageDepositPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageDepositPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeBoolean(payload.single());
            },
            buf -> new StorageDepositPayload(buf.readUUID(), buf.readBoolean()));

    @Override
    public Type<StorageDepositPayload> type() {
        return TYPE;
    }

    public static void handle(StorageDepositPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleDeposit(player, payload.channelId(), payload.single());
            }
        });
    }
}
