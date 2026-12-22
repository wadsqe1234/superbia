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

/** C2S: Shift+left-click on a stored type, taking one full stack directly into the player inventory. */
public record StorageQuickWithdrawPayload(UUID channelId, int typeId) implements CustomPacketPayload {
    public static final Type<StorageQuickWithdrawPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_quick_withdraw"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageQuickWithdrawPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                buf.writeVarInt(payload.typeId());
            },
            buf -> new StorageQuickWithdrawPayload(buf.readUUID(), buf.readVarInt()));

    @Override
    public Type<StorageQuickWithdrawPayload> type() {
        return TYPE;
    }

    public static void handle(StorageQuickWithdrawPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleQuickWithdraw(player, payload.channelId(), payload.typeId());
            }
        });
    }
}
