package com.superbia;

import net.neoforged.fml.loading.FMLEnvironment;

/**
 * 开发环境开关。
 *
 * 仅用于"仅开发环境需要"的东西（测试实体、调试命令）：正式打包的 jar 里这些必须不存在，
 * 避免玩家误召唤测试实体或用调试指令秒杀。
 */
public final class DevFlags {
    private DevFlags() {}

    /** 开发环境（runClient / runServer / build 的 dev jar）为 true；正式分发 jar 为 false。 */
    public static final boolean DEBUG_TOOLS = !FMLEnvironment.isProduction();
}
