package com.superbia.guide;

import com.superbia.api.GuideCategory;
import com.superbia.api.GuideEntry;
import com.superbia.api.GuideApi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 指导书条目的静态缓存（服务端从数据包读取，客户端同步覆盖）。 */
public final class GuideData {
    private GuideData() {}

    private static Map<String, GuideEntry> server = new LinkedHashMap<>();
    private static Map<String, GuideEntry> client = new LinkedHashMap<>();

    public static synchronized Map<String, GuideEntry> server() {
        return server;
    }

    /** 数据包重载完成后替换条目表，并合并通过 {@link GuideApi} 登记的附属条目。 */
    public static synchronized void setServer(Map<String, GuideEntry> entries) {
        Map<String, GuideEntry> merged = new LinkedHashMap<>(entries);
        GuideApi.mergeInto(merged);
        server = merged;
    }

    /** 运行期新增附属条目：服务端条目表已加载且无同名核心条目时立即并入。 */
    public static synchronized void addExternalEntry(String key, GuideEntry entry) {
        if (server.isEmpty() || server.containsKey(key)) {
            return;
        }
        server.put(key, entry);
    }

    /** 运行期移除此前由 API 并入的条目；只移除同一个登记实例。 */
    public static synchronized void removeExternalEntry(String key, GuideEntry registered) {
        if (server.get(key) == registered) {
            server.remove(key);
        }
    }

    public static synchronized Map<String, GuideEntry> client() {
        return client.isEmpty() ? server : client;
    }

    public static synchronized void setClient(Map<String, GuideEntry> entries) {
        client = entries;
    }

    /** 某一目录里可见的条目（研发系统已移除：全部常驻可见，只按目录筛选）。 */
    public static synchronized List<GuideEntry> visible(GuideCategory category) {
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
