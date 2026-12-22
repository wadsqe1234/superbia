package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.StorageLimits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** C2S (owner only): add a player to the whitelist by name (online or offline lookup). */
public record StorageWhitelistAddPayload(UUID channelId, String playerName) implements CustomPacketPayload {
    public static final Type<StorageWhitelistAddPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_whitelist_add"));
    /** Wire bound in UTF-8 bytes; the trimmed input is limited to 32 code points by the service. */
    public static final int MAX_PLAYER_NAME_BYTES = StorageLimits.MAX_PLAYER_NAME_CHARS * 2;

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageWhitelistAddPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.channelId());
                StorageCodecs.writeBoundedString(buf, payload.playerName(), MAX_PLAYER_NAME_BYTES);
            },
            buf -> new StorageWhitelistAddPayload(buf.readUUID(), buf.readUtf(MAX_PLAYER_NAME_BYTES)));

    @Override
    public Type<StorageWhitelistAddPayload> type() {
        return TYPE;
    }

    public static void handle(StorageWhitelistAddPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                StorageTerminalService.handleWhitelistAdd(player, payload.channelId(), payload.playerName());
            }
        });
    }
}
