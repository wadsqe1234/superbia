package com.superbia.research;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端 → 服务端：确认完成某个研发（解锁内容）。 */
public record ConfirmResearchPayload(ResourceLocation researchId) implements CustomPacketPayload {
    public static final Type<ConfirmResearchPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "confirm_research"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConfirmResearchPayload> CODEC =
            StreamCodec.composite(ResourceLocation.STREAM_CODEC, ConfirmResearchPayload::researchId,
                    ConfirmResearchPayload::new);

    @Override
    public Type<ConfirmResearchPayload> type() {
        return TYPE;
    }

    public static void handle(ConfirmResearchPayload payload, IPayloadContext context) {
        if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
            ResearchManager.confirm(player, payload.researchId());
        }
    }
}
