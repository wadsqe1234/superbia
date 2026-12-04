package com.superbia.research;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 读取 {@code data/superbia/research/*.json} 的研发定义。
 *
 * <p>与配方使用同一套重载机制（{@link SimpleJsonResourceReloadListener}），
 * 因此 {@code /reload} 也会重新读取研发定义。</p>
 */
public class ResearchReloadListener extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-research");

    public ResearchReloadListener() {
        super(new Gson(), "research");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, ResearchDefinition> parsed = new LinkedHashMap<>();
        int errors = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : files.entrySet()) {
            var result = ResearchDefinition.CODEC.parse(JsonOps.INSTANCE, entry.getValue());
            if (result.error().isPresent()) {
                errors++;
                LOGGER.error("[superbia/research] failed to parse {}: {}",
                        entry.getKey(), result.error().get().message());
                continue;
            }
            parsed.put(entry.getKey(), result.result().orElseThrow());
        }
        resolveCollisions(parsed);
        ResearchData.setServer(parsed);
        LOGGER.info("[superbia/research] loaded {} research node(s){}", parsed.size(),
                errors > 0 ? " (" + errors + " failed)" : "");
    }

    /**
     * 防止节点坐标重合：同一页里 (x, y) 相同的节点，按 id 排序后依次向右顺延。
     *
     * <p>这样即使数据包作者写重了坐标，界面里也不会互相盖住。</p>
     */
    private static void resolveCollisions(Map<ResourceLocation, ResearchDefinition> parsed) {
        Map<String, java.util.Set<Long>> used = new java.util.HashMap<>();
        java.util.List<ResourceLocation> ids = new java.util.ArrayList<>(parsed.keySet());
        java.util.Collections.sort(ids);
        for (ResourceLocation id : ids) {
            ResearchDefinition def = parsed.get(id);
            if (def == null) {
                continue;
            }
            String tier = def.tier().getSerializedName();
            var occupied = used.computeIfAbsent(tier, k -> new java.util.HashSet<>());
            int x = def.x();
            int y = def.y();
            while (!occupied.add(((long) x << 32) | (y & 0xFFFFFFFFL))) {
                x++;
            }
            if (x != def.x()) {
                LOGGER.warn("[superbia/research] {} coordinate collision on tier '{}', moved x {} -> {}",
                        id, tier, def.x(), x);
                parsed.put(id, new ResearchDefinition(def.tier(), def.hidden(), def.obfuscatedDesc(), def.icon(),
                        x, y, def.requires(), def.stages(), def.unlocks()));
            }
        }
    }
}
