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
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
 * Development-only integration-server smoke probe for the annihilation-bomb destruction config
 * gate. It flips the live {@code annihilation_bomb.allow_block_destruction} boolean through its
 * loaded config value, then drives the real item use and client-to-server launch payload handler
 * with a fake server player to check the full truth table:
 * <ul>
 *   <li>{@link OpenBombScreenPayload#blockDestructionAllowed()} always mirrors the live config;</li>
 *   <li>the spawned falling bomb's {@code destroyBlocks} flag is {@code requestedDestroy && allowed};</li>
 *   <li>each accepted launch still acquires its main chunk ticket, sets the 6000-tick cooldown and
 *       sends the launched overlay message, and discarding the bombs releases every ticket.</li>
 * </ul>
 * The original config value is restored in {@code finally}. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BombConfigGatingRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bomb-config-probe");
    private BombConfigGatingRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bomb-config-player".getBytes(StandardCharsets.UTF_8));
        ChunkPos chunk = new ChunkPos(120 >> 4, 120 >> 4);
        int baseOwners = NukeTicketLedger.activeOwners();
        boolean original = SuperbiaConfig.bombBlockDestructionAllowed();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        boolean visibilityNudged = false;
        try {
            LOG.info("[bomb-config-probe] bomb config gating smoke begin originalAllowDestruction={}", original);
            Field destroyField = FallingAnnihilationBomb.class.getDeclaredField("destroyBlocks");
            destroyField.setAccessible(true);

            GameProfile profile = new GameProfile(playerId, "ProbeConfigBomber");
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
            passed = check(fallingBombs(level).isEmpty()
                            && NukeTicketLedger.activeOwners() == baseOwners
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0
                            && !player.getCooldowns().isOnCooldown(bomb)
                            && player.getMainHandItem().is(ModItems.UNSTABLE_SUPERBIA_BOMB.get()),
                    passed, "fake bomber holds an idle unstable bomb, no falling bombs exist and the shared ticket ledger is at its baseline");

            nudgeChunkVisibility(level, chunk, FullChunkStatus.ENTITY_TICKING);
            visibilityNudged = true;

            // ---------- config OFF ----------
            SuperbiaConfig.BOMB_BLOCK_DESTRUCTION.set(false);
            boolean configOff = !SuperbiaConfig.bombBlockDestructionAllowed();
            drain(embedded);
            InteractionResult offUse = bomb.getItem().use(level, player, InteractionHand.MAIN_HAND);
            OpenBombScreenPayload offScreen = last(drain(embedded), OpenBombScreenPayload.class);
            passed = check(configOff && offUse == InteractionResult.CONSUME
                            && offScreen != null && !offScreen.blockDestructionAllowed()
                            && fallingBombs(level).isEmpty()
                            && !player.getCooldowns().isOnCooldown(bomb),
                    passed, "with allow_block_destruction=false item use returns CONSUME and sends OpenBombScreenPayload(false) without spawning or starting a cooldown");

            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(120, 120, true), context);
            List<Object> offDestroyPackets = drain(embedded);
            FallingAnnihilationBomb offDestroyBomb = bombAt(level, 120, 120);
            ClientboundSystemChatPacket offChat = lastPacket(offDestroyPackets, ClientboundSystemChatPacket.class);
            passed = check(offDestroyBomb != null && !destroyBlocksOf(destroyField, offDestroyBomb)
                            && fallingBombs(level).size() == 1
                            && NukeTicketLedger.activeOwners() == baseOwners + 1
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 1
                            && player.getCooldowns().isOnCooldown(bomb)
                            && player.getCooldowns().getCooldownPercent(bomb, 0.0F) > 0.0F
                            && offChat != null && offChat.overlay()
                            && offChat.content().getString().equals(
                                    Component.translatable("message.superbia.bomb.launched", 120, 120).getString()),
                    passed, "config false forces destroyBlocks=false on the spawned bomb even when the client payload requests destruction, while ticket, cooldown and overlay still apply");

            clearCooldown(player, bomb);
            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(122, 120, false), context);
            List<Object> offNoDestroyPackets = drain(embedded);
            FallingAnnihilationBomb offNoDestroyBomb = bombAt(level, 122, 120);
            passed = check(offNoDestroyBomb != null && !destroyBlocksOf(destroyField, offNoDestroyBomb)
                            && fallingBombs(level).size() == 2
                            && NukeTicketLedger.activeOwners() == baseOwners + 2
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 2
                            && player.getCooldowns().isOnCooldown(bomb)
                            && last(offNoDestroyPackets, OpenBombScreenPayload.class) == null,
                    passed, "config false with requestedDestroy=false spawns a second no-destruction bomb and the shared main ticket reaches refcount 2");

            // ---------- config ON ----------
            clearCooldown(player, bomb);
            SuperbiaConfig.BOMB_BLOCK_DESTRUCTION.set(true);
            boolean configOn = SuperbiaConfig.bombBlockDestructionAllowed();
            drain(embedded);
            InteractionResult onUse = bomb.getItem().use(level, player, InteractionHand.MAIN_HAND);
            OpenBombScreenPayload onScreen = last(drain(embedded), OpenBombScreenPayload.class);
            passed = check(configOn && onUse == InteractionResult.CONSUME
                            && onScreen != null && onScreen.blockDestructionAllowed()
                            && fallingBombs(level).size() == 2
                            && !player.getCooldowns().isOnCooldown(bomb),
                    passed, "after switching allow_block_destruction back to true item use sends OpenBombScreenPayload(true) again without spawning or starting a cooldown");

            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(124, 120, false), context);
            drain(embedded);
            FallingAnnihilationBomb onNoDestroyBomb = bombAt(level, 124, 120);
            passed = check(onNoDestroyBomb != null && !destroyBlocksOf(destroyField, onNoDestroyBomb)
                            && fallingBombs(level).size() == 3
                            && NukeTicketLedger.activeOwners() == baseOwners + 3
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 3
                            && player.getCooldowns().isOnCooldown(bomb),
                    passed, "config true with requestedDestroy=false still spawns a no-destruction bomb because the request flag is respected");

            clearCooldown(player, bomb);
            drain(embedded);
            BombLaunchPayload.handle(new BombLaunchPayload(126, 120, true), context);
            List<Object> onDestroyPackets = drain(embedded);
            FallingAnnihilationBomb onDestroyBomb = bombAt(level, 126, 120);
            ClientboundSystemChatPacket onChat = lastPacket(onDestroyPackets, ClientboundSystemChatPacket.class);
            passed = check(onDestroyBomb != null && destroyBlocksOf(destroyField, onDestroyBomb)
                            && fallingBombs(level).size() == 4
                            && NukeTicketLedger.activeOwners() == baseOwners + 4
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 4
                            && player.getCooldowns().isOnCooldown(bomb)
                            && player.getCooldowns().getCooldownPercent(bomb, 0.0F) > 0.0F
                            && onChat != null && onChat.overlay()
                            && onChat.content().getString().equals(
                                    Component.translatable("message.superbia.bomb.launched", 126, 120).getString()),
                    passed, "config true with requestedDestroy=true spawns a destruction bomb, the fourth main ticket claim and a fresh cooldown");

            for (FallingAnnihilationBomb entity : fallingBombs(level)) {
                entity.discard();
            }
            passed = check(fallingBombs(level).isEmpty()
                            && NukeTicketLedger.activeOwners() == baseOwners
                            && NukeTicketLedger.mainRefCount(chunk, NukeConstants.CHUNK_TICKET_RADIUS) == 0,
                    passed, "discarding all four falling bombs releases every ticket owner and the shared main ticket");
            LOG.info("[bomb-config-probe] bomb config gating smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bomb-config-probe] bomb config gating smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                SuperbiaConfig.BOMB_BLOCK_DESTRUCTION.set(original);
                for (FallingAnnihilationBomb entity : fallingBombs(level)) {
                    entity.discard();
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
                LOG.info("[bomb-config-probe] bomb config gating smoke cleanup complete (configRestored={} activeOwners={})",
                        SuperbiaConfig.bombBlockDestructionAllowed() == original, NukeTicketLedger.activeOwners());
            } catch (Throwable cleanupFailure) {
                LOG.error("[bomb-config-probe] bomb config gating smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static boolean destroyBlocksOf(Field destroyField, FallingAnnihilationBomb entity) throws IllegalAccessException {
        return destroyField.getBoolean(entity);
    }

    private static void clearCooldown(ServerPlayer player, ItemStack bomb) {
        player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(bomb));
    }

    private static FallingAnnihilationBomb bombAt(ServerLevel level, int x, int z) {
        FallingAnnihilationBomb found = null;
        for (FallingAnnihilationBomb entity : fallingBombs(level)) {
            if (Math.abs(entity.getX() - (x + 0.5D)) < 1e-6 && Math.abs(entity.getZ() - (z + 0.5D)) < 1e-6) {
                found = entity;
            }
        }
        return found;
    }

    private static List<FallingAnnihilationBomb> fallingBombs(ServerLevel level) {
        AABB box = new AABB(116.0D, 395.0D, 116.0D, 132.0D, 405.0D, 132.0D);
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
        LOG.info("[bomb-config-probe] PASS {} {}", passed + 1, description);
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
