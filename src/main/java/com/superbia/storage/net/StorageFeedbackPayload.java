package com.superbia.storage.net;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** S2C: feedback code (a {@code StorageFeedback} ordinal) shown in the status line of the open screen. */
public record StorageFeedbackPayload(int code) implements CustomPacketPayload {
    public static final Type<StorageFeedbackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "storage_feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageFeedbackPayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.code()),
            buf -> new StorageFeedbackPayload(buf.readVarInt()));

    @Override
    public Type<StorageFeedbackPayload> type() {
        return TYPE;
    }

    public static void handle(StorageFeedbackPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.storage.StorageClient.onFeedback(payload));
    }
}
