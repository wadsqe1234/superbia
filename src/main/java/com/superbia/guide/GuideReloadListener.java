package com.superbia.guide;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.superbia.api.GuideEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/** 读取 {@code data/superbia/guidebook/*.json} 的图鉴条目。 */
public class GuideReloadListener extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-guide");

    public GuideReloadListener() {
        super(new Gson(), "guidebook");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager,
                         ProfilerFiller profiler) {
        Map<String, GuideEntry> parsed = new LinkedHashMap<>();
        int errors = 0;
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            JsonElement root = file.getValue();
            JsonElement entriesElement = root.isJsonObject() && root.getAsJsonObject().has("entries")
                    ? root.getAsJsonObject().get("entries")
                    : root;
            var result = GuideEntry.LIST_CODEC.parse(JsonOps.INSTANCE, entriesElement);
            if (result.error().isPresent()) {
                errors++;
                LOGGER.error("[superbia/guide] failed to parse {}: {}",
                        file.getKey(), result.error().get().message());
                continue;
            }
            for (GuideEntry entry : result.result().orElseThrow()) {
                parsed.put("superbia:" + entry.id(), entry);
            }
        }
        GuideData.setServer(parsed);
        LOGGER.info("[superbia/guide] loaded {} guide entr(ies){}", parsed.size(),
                errors > 0 ? " (" + errors + " failed)" : "");
    }
}
