package com.superbia.storage.net;

import com.superbia.Superbia;
import com.superbia.storage.ReaderBindingService;
import com.superbia.storage.StorageTerminalService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C2S: remove the binding of the reader that owns the player's current terminal menu. */
public record StorageReaderUnbindPayload() implements CustomPacketPayload {
    public static final StorageReaderUnbindPayload INSTANCE = new StorageReaderUnbindPayload();

    public static final Type<StorageReaderUnbindPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_reader_unbind"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageReaderUnbindPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<StorageReaderUnbindPayload> type() {
        return TYPE;
    }

    public static void handle(StorageReaderUnbindPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ReaderBindingService.unbind(player, StorageTerminalService.requireTerminalMenu(player));
            }
        });
    }
}
