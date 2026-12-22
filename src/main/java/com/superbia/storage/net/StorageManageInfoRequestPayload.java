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

/** C2S: owner asks for fresh metadata and whitelist to manage a channel from the channel list. */
public record StorageManageInfoRequestPayload(UUID channelId) implements CustomPacketPayload {
    public static final Type<StorageManageInfoRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_manage_info_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageManageInfoRequestPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUUID(payload.channelId()),
            buf -> new StorageManageInfoRequestPayload(buf.readUUID()));

    @Override
    public Type<StorageManageInfoRequestPayload> type() {
        return TYPE;
    }

    public static void handle(StorageManageInfoRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleManageInfoRequest(player, payload.channelId());
            }
        });
    }
}
