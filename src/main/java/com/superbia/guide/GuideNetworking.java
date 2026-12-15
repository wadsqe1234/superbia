package com.superbia.guide;

import com.superbia.Superbia;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 指导书（私人智能终端）的数据加载与网络。
 *
 * <p>这里的三件事原本都挂在 {@code event/ResearchNetworking} 上：研发系统移除后那个类被删，
 * 结果终端打不开。指导书本身仍在，所以把它独立出来：</p>
 * <ul>
 *   <li>{@link Reload} —— 重载时读取 {@code data/superbia/guidebook/*.json}；</li>
 *   <li>{@link Payloads} —— 注册 {@code OpenTerminalPayload}（服务端→客户端：打开界面）
 *       与 {@code GuideSyncPayload}（服务端→客户端：同步条目表）；</li>
 *   <li>{@link Sync} —— 玩家进服 / {@code /reload} 后把条目表同步给客户端。</li>
 * </ul>
 */
public final class GuideNetworking {
    private GuideNetworking() {}

    /** 注册指导书的资源重载监听器（游戏总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Reload {
        private Reload() {}

        @SubscribeEvent
        public static void onAddReloadListener(AddReloadListenerEvent event) {
            event.addListener(new GuideReloadListener());
        }
    }

    /** 注册指导书相关的 payload（模组总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Payloads {
        private Payloads() {}

        @SubscribeEvent
        public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(OpenTerminalPayload.TYPE, OpenTerminalPayload.CODEC,
                    OpenTerminalPayload::handle);
            registrar.playToClient(GuideSyncPayload.TYPE, GuideSyncPayload.CODEC,
                    GuideSyncPayload::handle);
        }
    }

    /** 玩家进服 / 数据包重载后同步指导书条目（游戏总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Sync {
        private Sync() {}

        @SubscribeEvent
        public static void onDatapackSync(OnDatapackSyncEvent event) {
            GuideSyncPayload payload = GuideSyncPayload.ofServerData();
            event.getRelevantPlayers().forEach(player -> player.connection.send(payload));
        }
    }
}
