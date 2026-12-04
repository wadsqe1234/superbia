package com.superbia.event;

import com.superbia.Superbia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * 诊断用：服务器启动后打印研发数据包注册表的内容数量。
 *
 * <p>如果这里显示 0，说明数据包文件没有被加载（路径/编解码问题）；
 * 如果这行日志根本没有出现，说明 {@code DataPackRegistryEvent} 没被触发（总线问题）。</p>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ResearchDiagnostics {
    private static final org.slf4j.Logger LOGGER =
            org.slf4j.LoggerFactory.getLogger("superbia-research");

    private ResearchDiagnostics() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        LOGGER.info("[superbia/research] server definitions: {} node(s) -> {}",
                com.superbia.research.ResearchData.server().size(),
                com.superbia.research.ResearchData.server().keySet());
    }
}
