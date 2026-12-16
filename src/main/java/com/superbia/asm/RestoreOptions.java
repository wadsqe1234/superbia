package com.superbia.asm;

/** 启动期还原开关（JVM 系统属性）。 */
public final class RestoreOptions {
    private RestoreOptions() {}

    /** 总开关：false 时不接管处理器、不做任何还原。 */
    public static final boolean ENABLED = readBool("superbia.asm.enabled", true);
    /** 试运行：只记录将改写的内容，不改字节码。 */
    public static final boolean DRY_RUN = readBool("superbia.asm.dryRun", false);
    /** 逐调用点/逐方法输出改写明细。 */
    public static final boolean LOG_REWRITES = readBool("superbia.asm.logRewrites", false);

    private static boolean readBool(String key, boolean def) {
        String value = System.getProperty(key);
        return value == null ? def : Boolean.parseBoolean(value.trim());
    }
}
