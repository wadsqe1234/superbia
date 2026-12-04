package com.superbia.research;

import com.mojang.serialization.JsonOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * 服务端 → 客户端：把研发定义表发送过去（客户端 GUI / JEI 使用）。
 */
public record ResearchSyncPayload(String json) implements CustomPacketPayload {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-research");

    public static final Type<ResearchSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("superbia", "research_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResearchSyncPayload> CODEC =
            StreamCodec.of(
                    (buf, payload) -> buf.writeUtf(payload.json()),
                    buf -> new ResearchSyncPayload(buf.readUtf()));

    @Override
    public Type<ResearchSyncPayload> type() {
        return TYPE;
    }

    /** 服务端：把当前定义表序列化进载荷。 */
    public static ResearchSyncPayload ofServerData() {
        return new ResearchSyncPayload(
                ResearchData.MAP_CODEC.encodeStart(JsonOps.INSTANCE, ResearchData.server())
                        .getOrThrow(s -> new IllegalStateException("encode research: " + s))
                        .toString());
    }

    /** 客户端：解析并写入客户端缓存。 */
    public static void handle(ResearchSyncPayload payload, IPayloadContext context) {
        var result = ResearchData.MAP_CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(payload.json()));
        if (result.error().isPresent()) {
            LOGGER.error("[superbia/research] client sync parse failed: {}",
                    result.error().get().message());
            return;
        }
        Map<ResourceLocation, ResearchDefinition> map = result.result().orElseThrow();
        ResearchData.setClient(map);
        LOGGER.info("[superbia/research] client received {} research node(s)", map.size());
    }
}
