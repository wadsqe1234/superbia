package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: remove the binding of the reader that owns the player's current terminal menu. */
public record StorageReaderUnbindPayload() implements CustomPacketPayload {
    public static final StorageReaderUnbindPayload INSTANCE = new StorageReaderUnbindPayload();

    public static final Type<StorageReaderUnbindPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Superbia.MODID, "storage_reader_unbind"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageReaderUnbindPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<StorageReaderUnbindPayload> type() {
        return TYPE;
    }

}
