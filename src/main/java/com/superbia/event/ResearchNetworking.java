package com.superbia.event;

import com.superbia.Superbia;
import com.superbia.research.ResearchReloadListener;
import com.superbia.research.ResearchSyncPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 研发系统的加载与同步：
 * <ul>
 *   <li>服务端重载时读取 {@code data/superbia/research/*.json}；</li>
 *   <li>玩家进服 / {@code /reload} 后把定义表同步给客户端。</li>
 * </ul>
 */
public final class ResearchNetworking {
    private ResearchNetworking() {}

    /** 注册重载监听器（游戏总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Reload {
        private Reload() {}

        @SubscribeEvent
        public static void onAddReloadListener(AddReloadListenerEvent event) {
            event.addListener(new ResearchReloadListener());
            event.addListener(new com.superbia.guide.GuideReloadListener());
        }
    }

    /** 注册同步包（模组总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Payloads {
        private Payloads() {}

        @SubscribeEvent
        public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar registrar = event.registrar("1");
            registrar.playToClient(ResearchSyncPayload.TYPE, ResearchSyncPayload.CODEC,
                    ResearchSyncPayload::handle);
            registrar.playToServer(com.superbia.research.ConfirmResearchPayload.TYPE,
                    com.superbia.research.ConfirmResearchPayload.CODEC,
                    com.superbia.research.ConfirmResearchPayload::handle);
            registrar.playToServer(com.superbia.research.StartResearchPayload.TYPE,
                    com.superbia.research.StartResearchPayload.CODEC,
                    com.superbia.research.StartResearchPayload::handle);
            registrar.playToClient(com.superbia.guide.OpenTerminalPayload.TYPE,
                    com.superbia.guide.OpenTerminalPayload.CODEC,
                    com.superbia.guide.OpenTerminalPayload::handle);
            registrar.playToClient(com.superbia.guide.GuideSyncPayload.TYPE,
                    com.superbia.guide.GuideSyncPayload.CODEC,
                    com.superbia.guide.GuideSyncPayload::handle);
            registrar.playToClient(com.superbia.research.OpenResearchPayload.TYPE,
                    com.superbia.research.OpenResearchPayload.CODEC,
                    com.superbia.research.OpenResearchPayload::handle);
        }
    }

    /** 玩家进服 / 数据包重载后同步（游戏总线）。 */
    @EventBusSubscriber(modid = Superbia.MODID)
    public static final class Sync {
        private Sync() {}

        @SubscribeEvent
        public static void onDatapackSync(OnDatapackSyncEvent event) {
            ResearchSyncPayload payload = ResearchSyncPayload.ofServerData();
            com.superbia.guide.GuideSyncPayload guidePayload =
                    com.superbia.guide.GuideSyncPayload.ofServerData();
            event.getRelevantPlayers().forEach(player -> {
                player.connection.send(payload);
                player.connection.send(guidePayload);
            });
        }
    }
}
