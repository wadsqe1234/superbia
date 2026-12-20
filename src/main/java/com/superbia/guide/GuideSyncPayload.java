package com.superbia.guide;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.superbia.api.GuideEntry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 服务端 → 客户端：同步图鉴条目。 */
public record GuideSyncPayload(String json) implements CustomPacketPayload {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-guide");

    public static final Type<GuideSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("superbia", "guide_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GuideSyncPayload> CODEC =
            StreamCodec.of((buf, payload) -> buf.writeUtf(payload.json()),
                    buf -> new GuideSyncPayload(buf.readUtf()));

    @Override
    public Type<GuideSyncPayload> type() {
        return TYPE;
    }

    public static GuideSyncPayload ofServerData() {
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (GuideEntry entry : GuideData.server().values()) {
            GuideEntry.CODEC.encodeStart(JsonOps.INSTANCE, entry)
                    .result().ifPresent(array::add);
        }
        return new GuideSyncPayload(array.toString());
    }

    public static void handle(GuideSyncPayload payload, IPayloadContext context) {
        var result = GuideEntry.LIST_CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString(payload.json()));
        if (result.error().isPresent()) {
            LOGGER.error("[superbia/guide] client sync parse failed: {}",
                    result.error().get().message());
            return;
        }
        List<GuideEntry> entries = result.result().orElseThrow();
        Map<String, GuideEntry> map = new LinkedHashMap<>();
        for (GuideEntry entry : entries) {
            map.put("superbia:" + entry.id(), entry);
        }
        GuideData.setClient(map);
        LOGGER.info("[superbia/guide] client received {} guide entr(ies)", map.size());
    }
}
