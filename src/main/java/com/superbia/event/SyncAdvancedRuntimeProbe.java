package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.IntLongMap;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.ClosedReason;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.TypeEntry;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for advanced sync behavior with two fake players
 * temporarily registered in PlayerList.playersByUUID and ticks driven through StorageEvents:
 * two subscribers receiving the same delta, heavy snapshot interrupted by a content change whose
 * pending delta is flushed after completion, owner access-rule refresh packets, disconnected
 * subscriber cleanup, subscription replacement and multi-subscriber DELETED close broadcasts.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SyncAdvancedRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/sync-advanced-probe");
    private static final int HEAVY_COUNT = 60;
    private SyncAdvancedRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID p1Id = UUID.nameUUIDFromBytes("superbia-sync-advanced-one".getBytes(StandardCharsets.UTF_8));
        UUID p2Id = UUID.nameUUIDFromBytes("superbia-sync-advanced-two".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelCId = UUID.randomUUID();
        UUID driveAId = UUID.randomUUID();
        UUID driveCId = UUID.randomUUID();
        int passed = 0;
        FakeClient one = null;
        FakeClient two = null;
        Map<UUID, ServerPlayer> registeredByUuid = null;
        try {
            LOG.info("[sync-advanced-probe] sync advanced smoke begin");
            ChannelRecord channelA = data.createChannel(channelAId, "adv-chan", p1Id);
            channelA.mode = AccessMode.PRIVATE;
            channelA.whitelist.add(p2Id);
            DriveLedger driveA = data.getOrCreateDrive(driveAId, null);
            int diamondType = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldType = data.types.intern(new ItemStack(Items.EMERALD));
            int stoneType = data.types.intern(new ItemStack(Items.STONE));
            driveA.add(diamondType, 10L);
            driveA.add(emeraldType, 5L);
            driveA.add(stoneType, 2L);
            if (!channelA.ledger.mount(0, driveA)) {
                throw new AssertionError("channelA drive mount failed");
            }

            ChannelRecord channelC = data.createChannel(channelCId, "heavy-chan", p1Id);
            channelC.mode = AccessMode.PRIVATE;
            DriveLedger driveC = data.getOrCreateDrive(driveCId, null);
            int[] heavyTypeIds = new int[HEAVY_COUNT];
            long[] heavyCounts = new long[HEAVY_COUNT];
            String[] heavyNames = new String[HEAVY_COUNT];
            String padding = "y".repeat(1000);
            for (int i = 0; i < HEAVY_COUNT; i++) {
                String name = "adv-" + i + "-" + padding;
                ItemStack stack = new ItemStack(Items.DIAMOND);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
                int typeId = data.types.intern(stack);
                heavyTypeIds[i] = typeId;
                heavyCounts[i] = i + 1L;
                heavyNames[i] = name;
                driveC.add(typeId, heavyCounts[i]);
            }
            if (!channelC.ledger.mount(0, driveC)) {
                throw new AssertionError("channelC drive mount failed");
            }
            data.knownNames.put(p1Id, "SyncOne");
            data.knownNames.put(p2Id, "SyncTwo");

            one = new FakeClient(server, level, p1Id, "SyncOne");
            two = new FakeClient(server, level, p2Id, "SyncTwo");
            Field byUuidField = PlayerList.class.getDeclaredField("playersByUUID");
            byUuidField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, ServerPlayer> byUuid = (Map<UUID, ServerPlayer>) byUuidField.get(server.getPlayerList());
            registeredByUuid = byUuid;
            byUuid.put(p1Id, one.player);
            byUuid.put(p2Id, two.player);
            one.openTerminal();
            two.openTerminal();
            StorageTerminalMenu menuOne = one.menu();
            StorageTerminalMenu menuTwo = two.menu();
            passed = check(menuOne != null && menuTwo != null
                            && server.getPlayerList().getPlayer(p1Id) == one.player
                            && server.getPlayerList().getPlayer(p2Id) == two.player
                            && channelA.ledger.typeCount() == 3 && channelA.ledger.totalCount() == 17L
                            && channelA.ledger.revision() == 1L
                            && channelC.ledger.typeCount() == HEAVY_COUNT
                            && channelC.ledger.totalCount() == 1830L
                            && channelC.ledger.revision() == 1L,
                    passed, "two fake players are registered and both channels with drive ledgers are ready");

            // ---------- two subscribers on channel A ----------
            one.drain();
            StorageTerminalService.handleSubscribe(one.player, channelAId);
            List<Object> oneInitial = one.drain();
            StorageHeaderPayload headerOne = last(oneInitial, StorageHeaderPayload.class);
            StorageWhitelistPayload whitelistOne = last(oneInitial, StorageWhitelistPayload.class);
            StorageSnapshotCompletePayload completeOne = last(oneInitial, StorageSnapshotCompletePayload.class);
            int subOneA = manager.sync().subscriptionIdOf(p1Id);
            passed = check(manager.sync().isSubscribed(p1Id, channelAId) && subOneA != 0
                            && headerOne != null && headerOne.subscriptionId() == subOneA
                            && channelAId.equals(headerOne.channelId())
                            && "adv-chan".equals(headerOne.name())
                            && "SyncOne".equals(headerOne.ownerName())
                            && !headerOne.publicAccess() && headerOne.canManage()
                            && headerOne.installedDrives() == 1 && headerOne.typeCapacity() == 2048
                            && headerOne.typeCount() == 3 && headerOne.totalCount() == 17L
                            && headerOne.revision() == 1L
                            && whitelistOne != null && whitelistOne.entries().size() == 1
                            && p2Id.equals(whitelistOne.entries().get(0).id())
                            && "SyncTwo".equals(whitelistOne.entries().get(0).name())
                            && completeOne != null && completeOne.totalEntries() == 3
                            && completeOne.revision() == 1L,
                    passed, "owner subscribe reports counts, receives whitelist with cached names and snapshot completion");

            two.drain();
            StorageTerminalService.handleSubscribe(two.player, channelAId);
            List<Object> twoInitial = two.drain();
            StorageHeaderPayload headerTwo = last(twoInitial, StorageHeaderPayload.class);
            StorageSnapshotCompletePayload completeTwo = last(twoInitial, StorageSnapshotCompletePayload.class);
            int subTwoA = manager.sync().subscriptionIdOf(p2Id);
            passed = check(manager.sync().isSubscribed(p2Id, channelAId) && subTwoA != 0 && subTwoA != subOneA
                            && headerTwo != null && headerTwo.subscriptionId() == subTwoA
                            && channelAId.equals(headerTwo.channelId())
                            && "SyncOne".equals(headerTwo.ownerName())
                            && !headerTwo.publicAccess() && !headerTwo.canManage()
                            && headerTwo.typeCount() == 3 && headerTwo.totalCount() == 17L
                            && completeTwo != null && completeTwo.totalEntries() == 3
                            && last(twoInitial, StorageWhitelistPayload.class) == null,
                    passed, "whitelisted non-owner subscribe has its own subscription id, no whitelist packet and completes the snapshot");

            // ---------- one deposit fans out to both subscribers ----------
            one.drain();
            menuOne.setCarried(new ItemStack(Items.IRON_INGOT, 4));
            StorageTerminalService.handleDeposit(one.player, channelAId, false);
            List<Object> depositPackets = one.drain();
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> deltaOnePackets = one.drain();
            List<Object> deltaTwoPackets = two.drain();
            int ironType = data.types.find(new ItemStack(Items.IRON_INGOT));
            StorageDeltaPayload deltaOne = last(deltaOnePackets, StorageDeltaPayload.class);
            StorageDeltaPayload deltaTwo = last(deltaTwoPackets, StorageDeltaPayload.class);
            passed = check(feedback(depositPackets) == StorageFeedback.OK
                            && ironType >= 0 && channelA.ledger.getCount(ironType) == 4L
                            && channelA.ledger.totalCount() == 21L
                            && deltaMatches(deltaOne, subOneA, 1L, 2L, ironType, 4L, Items.IRON_INGOT, true)
                            && deltaMatches(deltaTwo, subTwoA, 1L, 2L, ironType, 4L, Items.IRON_INGOT, true),
                    passed, "one deposit flush fans out the same base 1 -> revision 2 delta to both subscribers");

            // ---------- heavy channel snapshot interrupted by a content change ----------
            one.drain();
            StorageTerminalService.handleSubscribe(one.player, channelCId);
            List<Object> heavyAll = new ArrayList<>(one.drain());
            List<StorageSnapshotChunkPayload> heavyChunks = new ArrayList<>();
            List<StorageSnapshotCompletePayload> heavyCompletes = new ArrayList<>();
            collect(heavyAll, StorageSnapshotChunkPayload.class, heavyChunks);
            collect(heavyAll, StorageSnapshotCompletePayload.class, heavyCompletes);
            StorageHeaderPayload heavyHeader = last(heavyAll, StorageHeaderPayload.class);
            int heavySub = manager.sync().subscriptionIdOf(p1Id);
            int initialHeavyRows = totalEntries(heavyChunks);
            passed = check(manager.sync().isSubscribed(p1Id, channelCId) && !manager.sync().isSubscribed(p1Id, channelAId)
                            && heavyHeader != null && heavyHeader.subscriptionId() == heavySub
                            && channelCId.equals(heavyHeader.channelId())
                            && heavyHeader.typeCount() == HEAVY_COUNT && heavyHeader.totalCount() == 1830L
                            && heavyHeader.revision() == 1L
                            && !heavyChunks.isEmpty() && initialHeavyRows > 0 && initialHeavyRows < HEAVY_COUNT
                            && heavyCompletes.isEmpty(),
                    passed, "heavy subscribe replaces the old subscription and starts a multi-tick snapshot that is not complete yet");

            int goldType = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            long insertedGold = channelC.ledger.insert(goldType, 7L, false);
            IntLongMap changed = new IntLongMap();
            changed.put(goldType, 1L);
            manager.afterContentMutation(channelC, changed);
            int heavyTicks = 0;
            while (heavyCompletes.isEmpty() && heavyTicks < 40) {
                StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
                heavyTicks++;
                List<Object> tickPackets = one.drain();
                heavyAll.addAll(tickPackets);
                collect(tickPackets, StorageSnapshotChunkPayload.class, heavyChunks);
                collect(tickPackets, StorageSnapshotCompletePayload.class, heavyCompletes);
            }
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> flushPackets = one.drain();
            heavyAll.addAll(flushPackets);
            collect(flushPackets, StorageDeltaPayload.class, new ArrayList<>());
            StorageSnapshotCompletePayload heavyComplete = heavyCompletes.isEmpty() ? null
                    : heavyCompletes.get(heavyCompletes.size() - 1);
            boolean chunkShapeOk = heavyChunks.size() >= 2 && heavyComplete != null;
            for (int i = 0; i < heavyChunks.size() && chunkShapeOk; i++) {
                StorageSnapshotChunkPayload chunk = heavyChunks.get(i);
                if (chunk.subscriptionId() != heavySub || chunk.sequence() != i
                        || chunk.entries().isEmpty()
                        || chunk.entries().size() > 128) {
                    chunkShapeOk = false;
                }
            }
            boolean snapshotEntriesOk = chunkShapeOk && heavyComplete.subscriptionId() == heavySub
                    && heavyComplete.totalEntries() == HEAVY_COUNT && heavyComplete.revision() == 1L;
            boolean[] heavySeen = new boolean[HEAVY_COUNT];
            int heavySeenCount = 0;
            if (snapshotEntriesOk) {
                outer:
                for (StorageSnapshotChunkPayload chunk : heavyChunks) {
                    for (TypeEntry entry : chunk.entries()) {
                        int typeId = entry.typeId();
                        if (typeId < 0 || typeId >= data.types.size()) {
                            snapshotEntriesOk = false;
                            break outer;
                        }
                        int heavyIndex = -1;
                        for (int i = 0; i < HEAVY_COUNT; i++) {
                            if (heavyTypeIds[i] == typeId) {
                                heavyIndex = i;
                                break;
                            }
                        }
                        if (heavyIndex < 0 || heavySeen[heavyIndex] || typeId == goldType
                                || entry.count() != heavyCounts[heavyIndex]
                                || !entry.descriptor().is(Items.DIAMOND)
                                || entry.descriptor().getCount() != 1) {
                            snapshotEntriesOk = false;
                            break outer;
                        }
                        Component customName = entry.descriptor().get(DataComponents.CUSTOM_NAME);
                        if (customName == null || !heavyNames[heavyIndex].equals(customName.getString())) {
                            snapshotEntriesOk = false;
                            break outer;
                        }
                        heavySeen[heavyIndex] = true;
                        heavySeenCount++;
                    }
                }
                snapshotEntriesOk = snapshotEntriesOk && heavySeenCount == HEAVY_COUNT;
            }
            passed = check(snapshotEntriesOk && heavyTicks >= 1 && heavyTicks < 40, passed,
                    "heavy snapshot completes across ticks with exact frozen rows and excludes the concurrent new type");

            int completeIndex = -1;
            int deltaIndex = -1;
            StorageDeltaPayload postSnapshotDelta = null;
            for (int i = 0; i < heavyAll.size(); i++) {
                if (heavyAll.get(i) instanceof ClientboundCustomPayloadPacket custom) {
                    if (custom.payload() instanceof StorageSnapshotCompletePayload) {
                        if (completeIndex < 0) {
                            completeIndex = i;
                        }
                    } else if (custom.payload() instanceof StorageDeltaPayload delta) {
                        deltaIndex = i;
                        postSnapshotDelta = delta;
                    }
                }
            }
            passed = check(insertedGold == 7L && goldType == ironType + 1
                            && channelC.ledger.getCount(goldType) == 7L
                            && channelC.ledger.totalCount() == 1837L
                            && channelC.ledger.revision() == 2L
                            && completeIndex >= 0 && deltaIndex > completeIndex
                            && deltaMatches(postSnapshotDelta, heavySub, 1L, 2L, goldType, 7L, Items.GOLD_INGOT, true)
                            && manager.sync().isSubscribed(p1Id, channelCId),
                    passed, "a content change during snapshot queues a delta that is flushed only after completion with revision 2");

            // ---------- owner access-rule refresh sends meta and whitelist ----------
            one.drain();
            manager.onAccessRulesChanged(channelC);
            List<Object> rulesPackets = one.drain();
            StorageChannelMetaPayload rulesMeta = last(rulesPackets, StorageChannelMetaPayload.class);
            StorageWhitelistPayload rulesWhitelist = last(rulesPackets, StorageWhitelistPayload.class);
            passed = check(rulesMeta != null && channelCId.equals(rulesMeta.channelId())
                            && "heavy-chan".equals(rulesMeta.name())
                            && "SyncOne".equals(rulesMeta.ownerName())
                            && !rulesMeta.publicAccess() && rulesMeta.installedDrives() == 1
                            && rulesMeta.typeCapacity() == 2048
                            && rulesWhitelist != null && channelCId.equals(rulesWhitelist.channelId())
                            && rulesWhitelist.entries().isEmpty()
                            && manager.sync().isSubscribed(p1Id, channelCId),
                    passed, "an allowed owner subscriber gets both refreshed channel meta and whitelist packets");

            // ---------- disconnected subscriber is removed silently on tick ----------
            Field disconnectedField = ServerPlayer.class.getDeclaredField("disconnected");
            disconnectedField.setAccessible(true);
            disconnectedField.setBoolean(two.player, true);
            two.drain();
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> disconnectTickPackets = two.drain();
            passed = check(!manager.sync().isSubscribed(p2Id, channelAId)
                            && last(disconnectTickPackets, StorageClosedPayload.class) == null
                            && manager.sync().isSubscribed(p1Id, channelCId),
                    passed, "a disconnected subscriber is silently removed on the next sync tick without a closed packet or affecting others");
            disconnectedField.setBoolean(two.player, false);
            two.openTerminal();
            menuTwo = two.menu();
            one.drain();
            two.drain();
            StorageTerminalService.handleSubscribe(two.player, channelAId);
            List<Object> twoReconnect = two.drain();
            StorageTerminalService.handleSubscribe(one.player, channelAId);
            List<Object> oneSwap = one.drain();
            passed = check(menuTwo != null
                            && manager.sync().isSubscribed(p2Id, channelAId)
                            && last(twoReconnect, StorageHeaderPayload.class) != null
                            && manager.sync().isSubscribed(p1Id, channelAId)
                            && !manager.sync().isSubscribed(p1Id, channelCId)
                            && last(oneSwap, StorageHeaderPayload.class) != null,
                    passed, "a reconnected player can subscribe again and the other player's subscription swaps cleanly back to channel A");

            // ---------- deleting the channel closes both subscribers ----------
            one.drain();
            two.drain();
            StorageTerminalService.handleDeleteChannel(one.player, channelAId);
            List<Object> oneDelete = one.drain();
            List<Object> twoDelete = two.drain();
            StorageClosedPayload oneClosed = last(oneDelete, StorageClosedPayload.class);
            StorageClosedPayload twoClosed = last(twoDelete, StorageClosedPayload.class);
            passed = check(feedback(oneDelete) == StorageFeedback.OK
                            && oneClosed != null && channelAId.equals(oneClosed.channelId())
                            && oneClosed.reason() == ClosedReason.DELETED.ordinal()
                            && twoClosed != null && channelAId.equals(twoClosed.channelId())
                            && twoClosed.reason() == ClosedReason.DELETED.ordinal()
                            && !manager.sync().isSubscribed(p1Id, channelAId)
                            && !manager.sync().isSubscribed(p2Id, channelAId)
                            && data.findChannel(channelAId) == null,
                    passed, "deleting channel A broadcasts DELETED closed packets to both subscribers and drops both subscriptions");

            LOG.info("[sync-advanced-probe] sync advanced smoke PASS assertions={} heavyChunks={} heavyTicks={}",
                    passed, heavyChunks.size(), heavyTicks);
        } catch (Throwable failure) {
            LOG.error("[sync-advanced-probe] sync advanced smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (one != null) {
                    one.close();
                    manager.sync().unsubscribe(one.player);
                    removeCaches(server, p1Id);
                }
                if (two != null) {
                    two.close();
                    manager.sync().unsubscribe(two.player);
                    removeCaches(server, p2Id);
                }
                if (registeredByUuid != null) {
                    registeredByUuid.remove(p1Id);
                    registeredByUuid.remove(p2Id);
                }
                data.channels.remove(channelAId);
                data.channels.remove(channelCId);
                data.drives.remove(driveAId);
                data.drives.remove(driveCId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[sync-advanced-probe] sync advanced smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[sync-advanced-probe] sync advanced smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static boolean deltaMatches(StorageDeltaPayload delta, int subscriptionId, long base, long revision,
                                        int typeId, long newCount, net.minecraft.world.item.Item item,
                                        boolean hasDescriptor) {
        if (delta == null || delta.subscriptionId() != subscriptionId
                || delta.baseRevision() != base || delta.revision() != revision
                || delta.deltas().size() != 1) {
            return false;
        }
        DeltaEntry entry = delta.deltas().get(0);
        if (entry.typeId() != typeId || entry.newCount() != newCount) {
            return false;
        }
        if (newCount == 0L) {
            return entry.descriptor() == null;
        }
        return hasDescriptor && entry.descriptor() != null && entry.descriptor().is(item)
                && entry.descriptor().getCount() == 1;
    }

    private static int totalEntries(List<StorageSnapshotChunkPayload> chunks) {
        int total = 0;
        for (StorageSnapshotChunkPayload chunk : chunks) {
            total += chunk.entries().size();
        }
        return total;
    }

    private static void removeCaches(MinecraftServer server, UUID playerId) {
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

    private static <T> void collect(List<Object> packets, Class<T> type, List<T> out) {
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                out.add(type.cast(custom.payload()));
            }
        }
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

    private static StorageFeedback feedback(List<Object> packets) {
        StorageFeedbackPayload payload = last(packets, StorageFeedbackPayload.class);
        return payload == null ? null : StorageFeedback.fromOrdinal(payload.code());
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[sync-advanced-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }

    private static final class FakeClient {
        final ServerPlayer player;
        final EmbeddedChannel channel;

        private FakeClient(MinecraftServer server, ServerLevel level, UUID id, String name) throws Exception {
            GameProfile profile = new GameProfile(id, name);
            this.player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            this.player.setPos(8.5D, 120.0D, 8.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, this.channel);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, this.player,
                    CommonListenerCookie.createInitial(profile, false));
            this.player.getInventory().setItem(0, new ItemStack(ModItems.PRIDE_TERMINAL.get()));
        }

        void openTerminal() {
            this.drain();
            StorageTerminalService.openTerminal(this.player);
            this.drain();
        }

        StorageTerminalMenu menu() {
            return this.player.containerMenu instanceof StorageTerminalMenu menu ? menu : null;
        }

        List<Object> drain() {
            this.channel.runPendingTasks();
            List<Object> packets = new ArrayList<>();
            Object message;
            while ((message = this.channel.readOutbound()) != null) {
                packets.add(message);
            }
            return packets;
        }

        void close() {
            if (this.player.containerMenu instanceof StorageTerminalMenu) {
                this.player.doCloseContainer();
            }
            this.channel.close();
        }
    }
}
