package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: the player pressed the Storage app on the terminal home screen. No fields. */
public record StorageOpenRequestPayload() implements CustomPacketPayload {
    public static final StorageOpenRequestPayload INSTANCE = new StorageOpenRequestPayload();

    public static final Type<StorageOpenRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_open_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageOpenRequestPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<StorageOpenRequestPayload> type() {
        return TYPE;
    }

}
