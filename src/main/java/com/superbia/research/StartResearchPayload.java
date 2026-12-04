package com.superbia.research;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端 → 服务端：手动开始某个研发。 */
public record StartResearchPayload(ResourceLocation researchId) implements CustomPacketPayload {
    public static final Type<StartResearchPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "start_research"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StartResearchPayload> CODEC =
            StreamCodec.composite(ResourceLocation.STREAM_CODEC, StartResearchPayload::researchId,
                    StartResearchPayload::new);

    @Override
    public Type<StartResearchPayload> type() {
        return TYPE;
    }

    public static void handle(StartResearchPayload payload, IPayloadContext context) {
        if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
            ResearchManager.start(player, payload.researchId());
        }
    }
}
