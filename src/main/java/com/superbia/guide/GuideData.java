package com.superbia.guide;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 指导书条目的静态缓存（服务端从数据包读取，客户端同步覆盖）。 */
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

    /** 某一目录里可见的条目（研发系统已移除：全部常驻可见，只按目录筛选）。 */
    public static List<GuideEntry> visible(GuideCategory category) {
        List<GuideEntry> list = new ArrayList<>();
        for (GuideEntry entry : client().values()) {
            if (entry.category() != category) {
                continue;
            }
            list.add(entry);
        }
        list.sort(java.util.Comparator.comparingInt(GuideEntry::order).thenComparing(GuideEntry::id));
        return list;
    }
}
