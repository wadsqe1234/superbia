package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.SuperbiaConfig;
import com.superbia.bomb.BombLaunchPayload;
import com.superbia.bomb.NukeConstants;
import com.superbia.bomb.NukeTicketLedger;
import com.superbia.bomb.OpenBombScreenPayload;
import com.superbia.entity.FallingAnnihilationBomb;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Development-only integration-server smoke probe for the bomb launch request path using a fake
 * server player and an IPayloadContext that runs enqueued work inline: item-open payload,
 * launch through BombLaunchPayload.handle, cooldown gating, range/coord checks, offhand fallback,
 * spawned entity and ticket claims, and ticket release on entity discard.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BombLaunchRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bomb-launch-probe");
    private static final BlockPos TEST_CHUNK_ANCHOR = new BlockPos(120, 0, 120);
    private BombLaunchRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bomb-launch-player".getBytes(StandardCharsets.UTF_8));
        ChunkPos chunk = new ChunkPos(TEST_CHUNK_ANCHOR.getX() >> 4, TEST_CHUNK_ANCHOR.getZ() >> 4);
        int baseOwners = NukeTicketLedger.activeOwners();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        boolean visibilityNudged = false;
        try {
            LOG.info("[bomb-launch-probe] bomb launch smoke begin");
            GameProfile profile = new GameProfile(playerId, "ProbeBomber");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(0.5D, 120.0D, 0.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            final ServerPlayer livePlayer = player;
            ServerGamePacketListenerImpl listener = new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            IPayloadContext context = new FakePayloadContext(listener, livePlayer);

            ItemStack bomb = new ItemStack(ModItems.UNSTABLE_SUPERBIA_BOMB.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, bomb);
            bomb = player.getItemInHand(InteractionHand.MAIN_HAND);

            drain(embedded);
            InteractionResult useResult = bomb.getItem().use(level, player, InteractionHand.MAIN_HAND);
            List<Object> packets = drain(embedded);
            OpenBombScreenPayload openScreen = last(packets, OpenBombScreenPayload.class);
            passed = check(useResult == InteractionResult.CONSUME && openScreen != null
                            && openScreen.blockDestructionAllowed() == SuperbiaConfig.bombBlockDestructionAllowed(),
                    passed, "bomb item use returns CONSUME and sends OpenBombScreenPayload with the configured destruction flag");

            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(120, 120, false), context);
            packets = drain(embedded);
            ClientboundSystemChatPacket launchedChat = lastPacket(packets, ClientboundSystemChatPacket.class);
            player.getCooldowns();
            passed = check(NukeTicketLedger.activeOwners() == baseOwners + 1
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1
                            && player.getCooldowns().isOnCooldown(bomb)
                            && player.getCooldowns().getCooldownPercent(bomb, 0.0F) > 0.0F
                            && launchedChat != null && launchedChat.overlay()
                            && launchedChat.content().getString().equals(
                                    Component.translatable("message.superbia.bomb.launched", 120, 120).getString()),
                    passed, "launch payload handler acquires the main ticket, sets a 6000-tick cooldown and sends the overlay message");

            nudgeChunkVisibility(level, chunk, FullChunkStatus.ENTITY_TICKING);
            visibilityNudged = true;
            List<FallingAnnihilationBomb> entities = fallingBombs(level);
            passed = check(entities.size() == 1
                            && Math.abs(entities.get(0).getX() - 120.5D) < 1e-6
                            && Math.abs(entities.get(0).getY() - FallingAnnihilationBomb.START_Y) < 1e-6
                            && Math.abs(entities.get(0).getZ() - 120.5D) < 1e-6,
                    passed, "a falling annihilation bomb entity spawns at the target column at START_Y=400");

            drain(embedded);
            InteractionResult cooldownUse = bomb.getItem().use(level, player, InteractionHand.MAIN_HAND);
            packets = drain(embedded);
            passed = check(cooldownUse == InteractionResult.FAIL
                            && last(packets, OpenBombScreenPayload.class) == null,
                    passed, "item use while on cooldown returns FAIL and does not send the open-screen payload");

            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(120, 120, false), context);
            packets = drain(embedded);
            passed = check(packets.isEmpty() && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && fallingBombs(level).size() == 1
                            && player.getCooldowns().isOnCooldown(bomb),
                    passed, "a second launch payload during cooldown is ignored without packets, entities or ticket changes");

            player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(bomb));
            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(2000, 0, false), context);
            packets = drain(embedded);
            ClientboundSystemChatPacket tooFarChat = lastPacket(packets, ClientboundSystemChatPacket.class);
            passed = check(tooFarChat != null && tooFarChat.overlay()
                            && tooFarChat.content().getString().equals(
                                    Component.translatable("gui.superbia.bomb.too_far").getString())
                            && !player.getCooldowns().isOnCooldown(bomb)
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && fallingBombs(level).size() == 1,
                    passed, "a target beyond the 1000-block launch range reports too_far without cooldown, entity or ticket changes");

            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(BombLaunchPayload.MAX_COORD + 1, 0, false), context);
            packets = drain(embedded);
            ClientboundSystemChatPacket rangeChat = lastPacket(packets, ClientboundSystemChatPacket.class);
            passed = check(rangeChat != null && rangeChat.overlay()
                            && rangeChat.content().getString().equals(
                                    Component.translatable("gui.superbia.bomb.out_of_range").getString())
                            && !player.getCooldowns().isOnCooldown(bomb)
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && fallingBombs(level).size() == 1,
                    passed, "a target coordinate beyond MAX_COORD reports out_of_range without cooldown, entity or ticket changes");

            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(120, 120, false), context);
            packets = drain(embedded);
            passed = check(packets.isEmpty() && !player.getCooldowns().isOnCooldown(bomb)
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && fallingBombs(level).size() == 1,
                    passed, "launch with no bomb in either hand does nothing");

            ItemStack offhandBomb = new ItemStack(ModItems.UNSTABLE_SUPERBIA_BOMB.get());
            player.setItemInHand(InteractionHand.OFF_HAND, offhandBomb);
            offhandBomb = player.getItemInHand(InteractionHand.OFF_HAND);
            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(125, 125, false), context);
            packets = drain(embedded);
            ClientboundSystemChatPacket offhandChat = lastPacket(packets, ClientboundSystemChatPacket.class);
            List<FallingAnnihilationBomb> twoEntities = fallingBombs(level);
            passed = check(NukeTicketLedger.activeOwners() == baseOwners + 2
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 2
                            && player.getCooldowns().isOnCooldown(offhandBomb)
                            && twoEntities.size() == 2
                            && offhandChat != null && offhandChat.overlay()
                            && offhandChat.content().getString().equals(
                                    Component.translatable("message.superbia.bomb.launched", 125, 125).getString()),
                    passed, "launch falls back to the offhand bomb and the shared main ticket key reaches refcount 2");

            for (FallingAnnihilationBomb entity : fallingBombs(level)) {
                entity.discard();
            }
            passed = check(fallingBombs(level).isEmpty()
                            && NukeTicketLedger.activeOwners() == baseOwners
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0,
                    passed, "discarding the falling bombs before handoff releases their owners and the shared main ticket");
            LOG.info("[bomb-launch-probe] bomb launch smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bomb-launch-probe] bomb launch smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (level != null) {
                    for (FallingAnnihilationBomb entity : fallingBombs(level)) {
                        entity.discard();
                    }
                }
                if (player != null) {
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                if (visibilityNudged) {
                    nudgeChunkVisibility(level, chunk, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[bomb-launch-probe] bomb launch smoke cleanup complete (activeOwners={})",
                        NukeTicketLedger.activeOwners());
            } catch (Throwable cleanupFailure) {
                LOG.error("[bomb-launch-probe] bomb launch smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static List<FallingAnnihilationBomb> fallingBombs(ServerLevel level) {
        AABB box = new AABB(118.0D, 395.0D, 118.0D, 130.0D, 405.0D, 130.0D);
        return level.getEntitiesOfClass(FallingAnnihilationBomb.class, box, Entity::isAlive);
    }

    private static void removePlayerListCache(MinecraftServer server, UUID playerId) {
        PlayerList playerList = server.getPlayerList();
        for (String fieldName : new String[]{"stats", "advancements"}) {
            try {
                Field field = PlayerList.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                if (field.get(playerList) instanceof Map<?, ?> map) {
                    map.remove(playerId);
                }
            } catch (ReflectiveOperationException ignored) {
                // Dev-only hygiene.
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void nudgeChunkVisibility(ServerLevel level, ChunkPos pos, FullChunkStatus status) {
        try {
            Field field = ServerLevel.class.getDeclaredField("entityManager");
            field.setAccessible(true);
            PersistentEntitySectionManager<Entity> entityManager =
                    (PersistentEntitySectionManager<Entity>) field.get(level);
            entityManager.updateChunkStatus(pos, status);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot access ServerLevel.entityManager", failure);
        }
    }

    private static List<Object> drain(EmbeddedChannel channel) {
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add(message);
        }
        return packets;
    }

    private static <T> T last(List<Object> packets, Class<T> type) {
        T found = null;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                found = type.cast(custom.payload());
            }
        }
        return found;
    }

    private static <T> T lastPacket(List<Object> packets, Class<T> type) {
        T found = null;
        for (Object packet : packets) {
            if (type.isInstance(packet)) {
                found = type.cast(packet);
            }
        }
        return found;
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bomb-launch-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }

    /** Inline payload context: enqueued work runs synchronously on the calling server thread. */
    private static final class FakePayloadContext implements IPayloadContext {
        private final ICommonPacketListener listener;
        private final ServerPlayer player;

        private FakePayloadContext(ICommonPacketListener listener, ServerPlayer player) {
            this.listener = listener;
            this.player = player;
        }

        @Override
        public ICommonPacketListener listener() {
            return this.listener;
        }

        @Override
        public Player player() {
            return this.player;
        }

        @Override
        public CompletableFuture<Void> enqueueWork(Runnable task) {
            task.run();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public <T> CompletableFuture<T> enqueueWork(Supplier<T> task) {
            return CompletableFuture.completedFuture(task.get());
        }

        @Override
        public PacketFlow flow() {
            return PacketFlow.SERVERBOUND;
        }

        @Override
        public void handle(Packet<?> packet) {
            throw new UnsupportedOperationException("probe context does not handle vanilla packets");
        }

        @Override
        public void handle(CustomPacketPayload payload) {
            throw new UnsupportedOperationException("probe context does not handle sub-payloads");
        }

        @Override
        public void finishCurrentTask(ConfigurationTask.Type type) {
            throw new UnsupportedOperationException("probe context has no configuration tasks");
        }
    }
}
