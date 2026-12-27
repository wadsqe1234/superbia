package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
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
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
 * Development-only integration-server smoke probe for the tick-driven storage sync service using
 * a fake server player temporarily registered in PlayerList.playersByUUID (synchronous handler;
 * removed before any real server tick): multi-tick snapshot chunk streaming, delta revision
 * sequencing/coalescing/tombstones, meta broadcasts, and DELETED/ACCESS_REVOKED close packets.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class SyncServiceRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/sync-probe");
    private static final int TYPE_COUNT = 100;
    private SyncServiceRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-sync-probe-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwner = UUID.nameUUIDFromBytes("superbia-sync-probe-other".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelCId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        StorageTerminalMenu menu = null;
        Map<UUID, ServerPlayer> registeredByUuid = null;
        try {
            LOG.info("[sync-probe] sync service smoke begin");
            ChannelRecord channelA = data.createChannel(channelAId, "sync-chan", playerId);
            channelA.mode = AccessMode.PRIVATE;
            DriveLedger drive = data.getOrCreateDrive(driveId, null);
            int[] typeIds = new int[TYPE_COUNT];
            long[] counts = new long[TYPE_COUNT];
            String[] names = new String[TYPE_COUNT];
            String padding = "x".repeat(1000);
            for (int i = 0; i < TYPE_COUNT; i++) {
                String name = "probe-" + i + "-" + padding;
                ItemStack stack = new ItemStack(Items.DIAMOND);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
                int typeId = data.types.intern(stack);
                typeIds[i] = typeId;
                counts[i] = i + 1L;
                names[i] = name;
                drive.add(typeId, counts[i]);
            }
            if (!channelA.ledger.mount(0, drive)) {
                throw new AssertionError("sync probe drive mount failed");
            }
            ChannelRecord channelC = data.createChannel(channelCId, "public-chan", otherOwner);
            channelC.mode = AccessMode.PUBLIC;
            data.knownNames.put(otherOwner, "OtherOwner");

            GameProfile profile = new GameProfile(playerId, "SyncPlayer");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            Field byUuidField = PlayerList.class.getDeclaredField("playersByUUID");
            byUuidField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<UUID, ServerPlayer> byUuid = (Map<UUID, ServerPlayer>) byUuidField.get(server.getPlayerList());
            registeredByUuid = byUuid;
            byUuid.put(playerId, player);
            player.getInventory().setItem(0, new ItemStack(ModItems.PRIDE_TERMINAL.get()));
            drain(embedded);
            StorageTerminalService.openTerminal(player);
            drain(embedded);
            menu = player.containerMenu instanceof StorageTerminalMenu m ? m : null;
            passed = check(menu != null && server.getPlayerList().getPlayer(playerId) == player
                            && channelA.ledger.typeCount() == TYPE_COUNT
                            && channelA.ledger.totalCount() == 5050L
                            && channelA.ledger.revision() == 1L,
                    passed, "fake player is temporarily registered and the 100-type 5050-count channel ledger is ready");

            List<StorageSnapshotChunkPayload> chunks = new ArrayList<>();
            List<StorageSnapshotCompletePayload> completes = new ArrayList<>();
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            List<Object> initial = drain(embedded);
            StorageHeaderPayload header = last(initial, StorageHeaderPayload.class);
            StorageWhitelistPayload whitelist = last(initial, StorageWhitelistPayload.class);
            int subscriptionId = manager.sync().subscriptionIdOf(playerId);
            passed = check(manager.sync().isSubscribed(playerId, channelAId) && subscriptionId != 0
                            && header != null && header.subscriptionId() == subscriptionId
                            && channelAId.equals(header.channelId())
                            && "sync-chan".equals(header.name())
                            && "SyncPlayer".equals(header.ownerName())
                            && !header.publicAccess() && header.canManage()
                            && header.installedDrives() == 1 && header.typeCapacity() == 2048
                            && header.typeCount() == TYPE_COUNT && header.totalCount() == 5050L
                            && header.revision() == 1L
                            && whitelist != null && whitelist.entries().isEmpty(),
                    passed, "subscribe header reports type/total counts, drives, capacity and anchor revision for the heavy channel");

            collectPayloads(initial, StorageSnapshotChunkPayload.class, chunks);
            collectPayloads(initial, StorageSnapshotCompletePayload.class, completes);
            int ticksUsed = 0;
            while (completes.isEmpty() && ticksUsed < 40) {
                manager.tick();
                ticksUsed++;
                List<Object> tickPackets = drain(embedded);
                collectPayloads(tickPackets, StorageSnapshotChunkPayload.class, chunks);
                collectPayloads(tickPackets, StorageSnapshotCompletePayload.class, completes);
            }
            StorageSnapshotCompletePayload complete = completes.isEmpty() ? null : completes.get(completes.size() - 1);
            boolean chunkShapeOk = chunks.size() >= 2 && complete != null;
            for (int i = 0; i < chunks.size() && chunkShapeOk; i++) {
                StorageSnapshotChunkPayload chunk = chunks.get(i);
                if (chunk.subscriptionId() != subscriptionId || chunk.sequence() != i
                        || chunk.entries().isEmpty()
                        || chunk.entries().size() > StorageSyncService.SNAPSHOT_MAX_ENTRIES_PER_CHUNK) {
                    chunkShapeOk = false;
                }
            }
            passed = check(chunkShapeOk && ticksUsed >= 1 && ticksUsed < 40, passed,
                    "heavy snapshot streams in sequence-numbered bounded chunks across multiple sync ticks");
            boolean entriesOk = complete != null && complete.subscriptionId() == subscriptionId
                    && complete.totalEntries() == TYPE_COUNT && complete.revision() == 1L;
            boolean[] seen = new boolean[TYPE_COUNT];
            int seenCount = 0;
            if (entriesOk) {
                outer:
                for (StorageSnapshotChunkPayload chunk : chunks) {
                    for (TypeEntry entry : chunk.entries()) {
                        int typeId = entry.typeId();
                        if (typeId < 0 || typeId >= TYPE_COUNT || typeIds[typeId] != typeId
                                || seen[typeId] || entry.count() != counts[typeId]
                                || !entry.descriptor().is(Items.DIAMOND)
                                || entry.descriptor().getCount() != 1) {
                            entriesOk = false;
                            break outer;
                        }
                        Component customName = entry.descriptor().get(DataComponents.CUSTOM_NAME);
                        if (customName == null || !names[typeId].equals(customName.getString())) {
                            entriesOk = false;
                            break outer;
                        }
                        seen[typeId] = true;
                        seenCount++;
                    }
                }
                entriesOk = entriesOk && seenCount == TYPE_COUNT;
            }
            passed = check(entriesOk && manager.sync().isSubscribed(playerId, channelAId), passed,
                    "all 100 snapshot rows carry exact counts and descriptors once, and the subscription remains live");

            int plainDiamondType = TYPE_COUNT;
            // ---------- delta: deposit 5 new plain diamonds ----------
            menu.setCarried(new ItemStack(Items.DIAMOND, 5));
            drain(embedded);
            StorageTerminalService.handleDeposit(player, channelAId, false);
            List<Object> opPackets = drain(embedded);
            manager.tick();
            List<Object> tickPackets = drain(embedded);
            StorageDeltaPayload delta1 = last(tickPackets, StorageDeltaPayload.class);
            DeltaEntry delta1Entry = delta1 != null && delta1.deltas().size() == 1 ? delta1.deltas().get(0) : null;
            passed = check(feedback(opPackets) == StorageFeedback.OK
                            && plainDiamondType == data.types.find(new ItemStack(Items.DIAMOND))
                            && channelA.ledger.getCount(plainDiamondType) == 5L
                            && delta1 != null && delta1.subscriptionId() == subscriptionId
                            && delta1.baseRevision() == 1L && delta1.revision() == 2L
                            && delta1Entry != null && delta1Entry.typeId() == plainDiamondType
                            && delta1Entry.newCount() == 5L
                            && delta1Entry.descriptor() != null
                            && delta1Entry.descriptor().is(Items.DIAMOND)
                            && delta1Entry.descriptor().getCount() == 1,
                    passed, "deposit queues a delta flushed on the next manager tick with base 1 -> revision 2 and final count 5");

            // ---------- delta: deposit 3 more coalesces to final count 8 ----------
            menu.setCarried(new ItemStack(Items.DIAMOND, 3));
            drain(embedded);
            StorageTerminalService.handleDeposit(player, channelAId, false);
            opPackets = drain(embedded);
            manager.tick();
            tickPackets = drain(embedded);
            StorageDeltaPayload delta2 = last(tickPackets, StorageDeltaPayload.class);
            DeltaEntry delta2Entry = delta2 != null && delta2.deltas().size() == 1 ? delta2.deltas().get(0) : null;
            passed = check(feedback(opPackets) == StorageFeedback.OK
                            && channelA.ledger.getCount(plainDiamondType) == 8L
                            && delta2 != null && delta2.subscriptionId() == subscriptionId
                            && delta2.baseRevision() == 2L && delta2.revision() == 3L
                            && delta2Entry != null && delta2Entry.typeId() == plainDiamondType
                            && delta2Entry.newCount() == 8L,
                    passed, "a second deposit flushes base 2 -> revision 3 with the coalesced final count 8");

            // ---------- delta: extract all 8 produces a tombstone ----------
            menu.setCarried(ItemStack.EMPTY);
            drain(embedded);
            StorageTerminalService.handleExtract(player, channelAId, plainDiamondType, 8);
            opPackets = drain(embedded);
            manager.tick();
            tickPackets = drain(embedded);
            StorageDeltaPayload delta3 = last(tickPackets, StorageDeltaPayload.class);
            DeltaEntry delta3Entry = delta3 != null && delta3.deltas().size() == 1 ? delta3.deltas().get(0) : null;
            passed = check(feedback(opPackets) == StorageFeedback.OK
                            && menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 8
                            && channelA.ledger.getCount(plainDiamondType) == 0L
                            && delta3 != null && delta3.baseRevision() == 3L && delta3.revision() == 4L
                            && delta3Entry != null && delta3Entry.typeId() == plainDiamondType
                            && delta3Entry.newCount() == 0L && delta3Entry.descriptor() == null,
                    passed, "extracting the whole type emits a tombstone delta (count 0, null descriptor) at revision 4");

            // ---------- rename broadcasts meta to the live subscriber ----------
            drain(embedded);
            StorageTerminalService.handleRename(player, channelAId, "sync-renamed");
            List<Object> renamePackets = drain(embedded);
            int metaBroadcasts = 0;
            for (StorageChannelMetaPayload meta : payloads(renamePackets, StorageChannelMetaPayload.class)) {
                if (channelAId.equals(meta.channelId()) && "sync-renamed".equals(meta.name())
                        && "SyncPlayer".equals(meta.ownerName()) && !meta.publicAccess()
                        && meta.installedDrives() == 1 && meta.typeCapacity() == 2048) {
                    metaBroadcasts++;
                }
            }
            passed = check("sync-renamed".equals(channelA.name) && channelA.metaRevision == 1L
                            && feedback(renamePackets) == StorageFeedback.OK
                            && metaBroadcasts >= 2,
                    passed, "rename broadcasts metadata to the registered subscriber and also sends manage info");

            // ---------- channel deletion sends a DELETED closed packet ----------
            drain(embedded);
            StorageTerminalService.handleDeleteChannel(player, channelAId);
            List<Object> deletePackets = drain(embedded);
            StorageClosedPayload deleted = last(deletePackets, StorageClosedPayload.class);
            passed = check(deleted != null && channelAId.equals(deleted.channelId())
                            && deleted.reason() == ClosedReason.DELETED.ordinal()
                            && feedback(deletePackets) == StorageFeedback.OK
                            && data.findChannel(channelAId) == null
                            && !manager.sync().isSubscribed(playerId, channelAId),
                    passed, "channel deletion sends StorageClosedPayload(DELETED) to the live subscriber and drops the subscription");

            // ---------- public channel subscribe (non-owner) ----------
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelCId);
            List<Object> publicPackets = drain(embedded);
            StorageHeaderPayload headerC = last(publicPackets, StorageHeaderPayload.class);
            StorageSnapshotCompletePayload completeC = last(publicPackets, StorageSnapshotCompletePayload.class);
            passed = check(manager.sync().isSubscribed(playerId, channelCId)
                            && headerC != null && channelCId.equals(headerC.channelId())
                            && "public-chan".equals(headerC.name())
                            && "OtherOwner".equals(headerC.ownerName())
                            && headerC.publicAccess() && !headerC.canManage()
                            && headerC.installedDrives() == 0 && headerC.typeCapacity() == 0
                            && headerC.typeCount() == 0 && headerC.totalCount() == 0L
                            && completeC != null && completeC.totalEntries() == 0
                            && last(publicPackets, StorageWhitelistPayload.class) == null,
                    passed, "non-owner public subscription gets header and empty-snapshot completion without a whitelist packet");

            // ---------- access rules change while still allowed ----------
            drain(embedded);
            manager.onAccessRulesChanged(channelC);
            List<Object> allowedPackets = drain(embedded);
            StorageChannelMetaPayload allowedMeta = last(allowedPackets, StorageChannelMetaPayload.class);
            passed = check(allowedMeta != null && channelCId.equals(allowedMeta.channelId())
                            && "public-chan".equals(allowedMeta.name())
                            && "OtherOwner".equals(allowedMeta.ownerName())
                            && allowedMeta.publicAccess()
                            && allowedMeta.installedDrives() == 0 && allowedMeta.typeCapacity() == 0
                            && last(allowedPackets, StorageClosedPayload.class) == null
                            && manager.sync().isSubscribed(playerId, channelCId),
                    passed, "access-rule change while still allowed refreshes metadata without closing the subscription");

            // ---------- access revocation closes with ACCESS_REVOKED ----------
            channelC.mode = AccessMode.PRIVATE;
            drain(embedded);
            manager.onAccessRulesChanged(channelC);
            List<Object> revokedPackets = drain(embedded);
            StorageClosedPayload revoked = last(revokedPackets, StorageClosedPayload.class);
            passed = check(revoked != null && channelCId.equals(revoked.channelId())
                            && revoked.reason() == ClosedReason.ACCESS_REVOKED.ordinal()
                            && !manager.sync().isSubscribed(playerId, channelCId)
                            && last(revokedPackets, StorageChannelMetaPayload.class) == null,
                    passed, "switching the public channel to private revokes the non-owner subscriber with ACCESS_REVOKED");

            LOG.info("[sync-probe] sync service smoke PASS assertions={} snapshotChunks={} snapshotTicks={}",
                    passed, chunks.size(), ticksUsed);
        } catch (Throwable failure) {
            LOG.error("[sync-probe] sync service smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    if (menu != null && player.containerMenu == menu) {
                        player.doCloseContainer();
                    }
                    manager.sync().unsubscribe(player);
                }
                if (registeredByUuid != null) {
                    registeredByUuid.remove(playerId);
                }
                if (player != null) {
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                data.channels.remove(channelAId);
                data.channels.remove(channelCId);
                data.drives.remove(driveId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[sync-probe] sync service smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[sync-probe] sync service smoke cleanup FAILED", cleanupFailure);
            }
        }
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

    private static List<Object> drain(EmbeddedChannel channel) {
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add(message);
        }
        return packets;
    }

    private static <T> List<T> payloads(List<Object> packets, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                found.add(type.cast(custom.payload()));
            }
        }
        return found;
    }

    private static <T> void collectPayloads(List<Object> packets, Class<T> type, List<T> out) {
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
        LOG.info("[sync-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
