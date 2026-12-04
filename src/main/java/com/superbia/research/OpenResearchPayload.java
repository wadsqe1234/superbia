package com.superbia.research;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：打开研发界面。
 *
 * <p>界面本身是纯客户端绘制（读 {@link ResearchData#client()} 与同步来的进度），
 * 所以只需要一个空的触发包。</p>
 */
public record OpenResearchPayload() implements CustomPacketPayload {
    public static final OpenResearchPayload INSTANCE = new OpenResearchPayload();

    public static final Type<OpenResearchPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "open_research"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenResearchPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<OpenResearchPayload> type() {
        return TYPE;
    }

    public static void send(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, INSTANCE);
    }

    public static void handle(OpenResearchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.ClientResearch.open());
    }
}
