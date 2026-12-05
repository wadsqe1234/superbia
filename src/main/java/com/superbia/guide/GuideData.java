package com.superbia.guide;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 图鉴条目的静态缓存（服务端从数据包读取，客户端用同步来的副本）。 */
public final class GuideData {
    private GuideData() {}

    private static Map<String, GuideEntry> server = new LinkedHashMap<>();
    private static Map<String, GuideEntry> client = new LinkedHashMap<>();

    public static Map<String, GuideEntry> server() {
        return server;
    }

    public static void setServer(Map<String, GuideEntry> entries) {
        server = entries;
    }

    public static Map<String, GuideEntry> client() {
        return client.isEmpty() ? server : client;
    }

    public static void setClient(Map<String, GuideEntry> entries) {
        client = entries;
    }

    /** 锁组是否已解锁（任一已完成节点包含该组即算解锁）。 */
    private static boolean isGroupUnlocked(com.superbia.research.ResearchProgress progress,
                                            String group) {
        var defs = com.superbia.research.ResearchData.client();
        if (defs.isEmpty()) {
            defs = com.superbia.research.ResearchData.server();
        }
        // 1) 作为“锁组”：任一已完成节点的 unlocks 包含它
        for (var entry : defs.entrySet()) {
            if (entry.getValue().unlocks().contains(group)
                    && progress.isCompleted(entry.getKey())) {
                return true;
            }
        }
        // 2) 作为“研发节点 id”：直接检查该节点是否已完成
        return progress.isCompleted(ResourceLocation.fromNamespaceAndPath("superbia", group));
    }

    /** 某阶段内、玩家可见的条目（按 id 排序）。 */
    public static List<GuideEntry> visible(com.superbia.research.ResearchTier tier,
                                           com.superbia.research.ResearchProgress progress) {
        List<GuideEntry> list = new ArrayList<>();
        for (GuideEntry entry : client().values()) {
            if (entry.tier() != tier) {
                continue;
            }
            if (progress != null && !entry.unlock().isBlank()
                    && !isGroupUnlocked(progress, entry.unlock())) {
                continue;
            }
            list.add(entry);
        }
        list.sort((a, b) -> a.id().compareTo(b.id()));
        return list;
    }
}
