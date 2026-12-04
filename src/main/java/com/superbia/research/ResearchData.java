package com.superbia.research;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 研发定义的静态缓存（方案 A：重载监听器 + 网络同步，不依赖数据包注册表）。
 *
 * <ul>
 *   <li>{@link #server()}：服务端从数据包读取后的定义表；</li>
 *   <li>{@link #client()}：客户端收到同步包后的定义表，供 GUI / JEI 使用。</li>
 * </ul>
 */
public final class ResearchData {
    private ResearchData() {}

    /** 整个定义表（id → 定义）的编解码器，网络同步也用它。 */
    public static final Codec<Map<ResourceLocation, ResearchDefinition>> MAP_CODEC =
            Codec.unboundedMap(ResourceLocation.CODEC, ResearchDefinition.CODEC);

    private static Map<ResourceLocation, ResearchDefinition> server = new LinkedHashMap<>();
    private static Map<ResourceLocation, ResearchDefinition> client = new LinkedHashMap<>();

    public static Map<ResourceLocation, ResearchDefinition> server() {
        return server;
    }

    public static void setServer(Map<ResourceLocation, ResearchDefinition> definitions) {
        server = definitions;
    }

    public static Map<ResourceLocation, ResearchDefinition> client() {
        return client;
    }

    public static void setClient(Map<ResourceLocation, ResearchDefinition> definitions) {
        client = definitions;
    }

    /** 客户端优先用同步来的数据，没有时退回服务端缓存（单人游戏两者相同）。 */
    public static Map<ResourceLocation, ResearchDefinition> best() {
        return client.isEmpty() ? server : client;
    }
}
