package com.superbia.bomb;

import com.superbia.Superbia;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端 → 客户端：该次湮灭弹的全部伤害脉冲已结束（用于精确对齐高温滤镜时长）。 */
public record NukeDamageEndPayload(double x, double y, double z) implements CustomPacketPayload {
    public static final Type<NukeDamageEndPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "nuke_damage_end"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NukeDamageEndPayload> CODEC =
            StreamCodec.of((buf, payload) -> {
                        buf.writeDouble(payload.x());
                        buf.writeDouble(payload.y());
                        buf.writeDouble(payload.z());
                    },
                    buf -> new NukeDamageEndPayload(buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<NukeDamageEndPayload> type() {
        return TYPE;
    }

    /** 发给同维度且在观测半径（256 格）内的玩家，与引爆演出的接收者一致。 */
    public static void sendToObservers(ServerLevel level, double x, double y, double z) {
        double limit = (double) NukeConstants.OBSERVE_RADIUS * NukeConstants.OBSERVE_RADIUS;
        NukeDamageEndPayload payload = new NukeDamageEndPayload(x, y, z);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= limit) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    public static void handle(NukeDamageEndPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.superbia.client.NukeClientEffects.onDamageEnd(payload));
    }
}
