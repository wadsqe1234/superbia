package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端 → 客户端：宣告一次正在下落的湮灭打击（用于落地前的 WARN 预警）。 */
public record NukeStrikePayload(ResourceLocation dimension, double x, double y, double z, int fuseTicks)
        implements CustomPacketPayload {
    public static final Type<NukeStrikePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "nuke_strike"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NukeStrikePayload> CODEC =
            StreamCodec.of((buf, payload) -> {
                        buf.writeUtf(payload.dimension().toString());
                        buf.writeDouble(payload.x());
                        buf.writeDouble(payload.y());
                        buf.writeDouble(payload.z());
                        buf.writeVarInt(payload.fuseTicks());
                    },
                    buf -> new NukeStrikePayload(ResourceLocation.parse(buf.readUtf()),
                            buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt()));

    @Override
    public Type<NukeStrikePayload> type() {
        return TYPE;
    }

    /** 发给同维度的所有玩家；客户端按自身到爆心的距离决定是否显示 WARN。 */
    public static void sendToLevel(ServerLevel level, double x, double y, double z, int fuseTicks) {
        ResourceLocation dim = level.dimension().location();
        NukeStrikePayload payload = new NukeStrikePayload(dim, x, y, z, fuseTicks);
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static void handle(NukeStrikePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.NukeClientEffects.onStrike(payload));
    }
}
