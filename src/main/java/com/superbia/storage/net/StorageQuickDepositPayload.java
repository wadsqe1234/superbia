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

/** C2S: Shift+left-click on a player inventory slot, depositing that stack directly into storage. */
public record StorageQuickDepositPayload(UUID channelId, int inventorySlot) implements CustomPacketPayload {
    public static final Type<StorageQuickDepositPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_quick_deposit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageQuickDepositPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeVarInt(payload.inventorySlot());
            },
            buf -> new StorageQuickDepositPayload(buf.readUUID(), buf.readVarInt()));

    @Override
    public Type<StorageQuickDepositPayload> type() {
        return TYPE;
    }

    public static void handle(StorageQuickDepositPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleQuickDeposit(player, payload.channelId(), payload.inventorySlot());
            }
        });
    }
}
