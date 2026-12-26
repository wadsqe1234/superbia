package com.superbia.api;

import com.superbia.guide.GuideData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 附属向指导书注册条目的入口。
 * 注册的条目由核心在每次数据包重载后自动并入服务端条目表并随原有同步发给客户端；
 * 核心自带条目优先，重复 id 会被拒绝，注销只对通过本入口注册的条目生效。
 */
public final class GuideApi {
    private static final Logger LOGGER = LoggerFactory.getLogger("superbia-guide");
    private static final Map<String, GuideEntry> REGISTERED = new LinkedHashMap<>();

    private GuideApi() {}

    private static String key(String id) {
        return "superbia:" + id;
    }

    /**
     * 注册一个附属指导书条目，建议在附属模组初始化阶段调用。
     * 条目会在下一次同步 / 数据包重载时出现在客户端。
     *
     * @return 是否登记成功；重复 id 返回 false
     */
    public static boolean register(GuideEntry entry) {
        Objects.requireNonNull(entry, "entry");
        String key = key(entry.id());
        synchronized (REGISTERED) {
            if (REGISTERED.containsKey(key)) {
                LOGGER.warn("[superbia/guide] duplicate add-on guide entry ignored: {}", key);
                return false;
            }
            REGISTERED.put(key, entry);
        }
        GuideData.addExternalEntry(key, entry);
        return true;
    }

    /**
     * 注销此前通过 {@link #register(GuideEntry)} 登记的条目。
     * 客户端在下一次同步 / 数据包重载后不再显示该条目；核心自带条目不受影响。
     *
     * @return 是否找到并移除
     */
    public static boolean unregister(String id) {
        Objects.requireNonNull(id, "id");
        String key = key(id);
        GuideEntry removed;
        synchronized (REGISTERED) {
            removed = REGISTERED.remove(key);
        }
        if (removed == null) {
            return false;
        }
        GuideData.removeExternalEntry(key, removed);
        return true;
    }

    /** 核心数据包重载时把已登记的附属条目并入服务端条目表；不与核心条目冲突时追加。 */
    public static void mergeInto(Map<String, GuideEntry> entries) {
        synchronized (REGISTERED) {
            for (Map.Entry<String, GuideEntry> entry : REGISTERED.entrySet()) {
                if (entries.containsKey(entry.getKey())) {
                    LOGGER.warn("[superbia/guide] add-on guide entry '{}' conflicts with a core entry and is ignored",
                            entry.getKey());
                } else {
                    entries.put(entry.getKey(), entry.getValue());
                }
            }
        }
    }
}
