package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.client.storage.StorageClientState;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageEvents;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageSyncService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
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
 * Development-only integration-server smoke probe for the live sync notifications produced by
 * adding and removing drives on a bound array ({@code StorageBayService.trySetBaySlot}), observed
 * both at the wire payload level and through the pure client-side data model:
 * <ul>
 *   <li>a subscribed owner starts SYNCED with diamond 9 + emerald 2 at revision 1, one drive and
 *       capacity 2048;</li>
 *   <li>writing a pre-seeded second drive (diamond 3 + gold 4) into slot 5 immediately emits one
 *       {@code StorageChannelMetaPayload} (2 drives, capacity 4096) and no delta yet; the next tick
 *       emits one delta base 1 -&gt; 2 carrying diamond=12 and gold=4, which adds the gold row and
 *       updates diamond in {@link StorageClientState};</li>
 *   <li>removing drive 1 from slot 0 immediately emits meta with 1 drive / capacity 2048; the next
 *       tick emits one delta base 2 -&gt; 3 with diamond=3, gold=4 and an emerald tombstone, which
 *       removes the emerald row on the client;</li>
 *   <li>removing the second drive empties the channel (meta 0 drives / capacity 0), the next tick
 *       emits tombstones for diamond and gold, and the client ends SYNCED with no rows and zero
 *       derived totals while the channel stays bound to the array.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BayChangeSyncNotifyRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/bay-sync-notify-probe");
    private BayChangeSyncNotifyRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        StorageSyncService sync = manager.sync();
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-bay-sync-notify-player".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        BlockPos pos = new BlockPos(560, 140, 560);
        BlockState original = level.getBlockState(pos);
        UUID drive1Id = null;
        UUID drive2Id = null;
        DriveArrayBlockEntity be = null;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        Map<UUID, ServerPlayer> registeredByUuid = null;
        int passed = 0;
        try {
            LOG.info("[bay-sync-notify-probe] bay change sync notify smoke begin at {}", pos);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            data.knownNames.put(playerId, "ProbeBaySync");

            level.setBlock(pos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof DriveArrayBlockEntity blockEntity)) {
                throw new AssertionError("drive array block entity not created");
            }
            be = blockEntity;
            manager.onArrayLoaded(be);
            StorageFeedback put0 = StorageBayService.trySetBaySlot(be, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            drive1Id = driveIdOf(be.drives.get(0));
            if (put0 != StorageFeedback.OK || drive1Id == null) {
                throw new AssertionError("drive 1 setup failed: " + put0);
            }
            DriveLedger ledger1 = data.findDrive(drive1Id);
            ledger1.add(diamondId, 9L);
            ledger1.add(emeraldId, 2L);
            ChannelRecord channel = data.createChannel(channelId, "bay-notify-chan", playerId);
            channel.mode = AccessMode.PRIVATE;
            StorageFeedback mount = manager.mountChannel(be, channel);
            if (mount != StorageFeedback.OK) {
                throw new AssertionError("channel mount failed: " + mount);
            }

            GameProfile profile = new GameProfile(playerId, "ProbeBaySync");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(pos.getX() + 1.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D);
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
            drain(embedded);
            sync.subscribe(player, channelId);
            List<Object> initialPackets = drain(embedded);
            StorageClientState client = new StorageClientState();
            client.setSortMode(StorageClientState.SortMode.COUNT_DESC);
            boolean initialResync = feed(client, initialPackets);
            int subId = sync.subscriptionIdOf(playerId);
            passed = check(!initialResync && subId != 0 && client.phase == StorageClientState.SyncPhase.SYNCED
                            && channelId.equals(client.currentChannelId) && client.subscriptionId == subId
                            && client.localRevision == 1L && client.rows.size() == 2
                            && client.rows.get(diamondId).count == 9L && client.rows.get(emeraldId).count == 2L
                            && client.derivedTypeCount() == 2 && client.derivedTotalCount() == 11L
                            && client.header != null && client.header.installedDrives() == 1
                            && client.header.typeCapacity() == 2048 && client.header.typeCount() == 2
                            && client.header.totalCount() == 11L && client.header.revision() == 1L
                            && channel.ledger.driveCount() == 1 && channel.ledger.typeCount() == 2
                            && channel.ledger.totalCount() == 11L && channel.ledger.revision() == 1L,
                    passed, "subscribing to the bound one-drive channel settles StorageClientState SYNCED at revision 1 with diamond 9 + emerald 2, header 1 drive / capacity 2048 / 2 types / 11 items");

            // ---------- add a pre-seeded second drive at slot 5 ----------
            drive2Id = UUID.randomUUID();
            DriveLedger ledger2 = data.getOrCreateDrive(drive2Id, null);
            ledger2.add(diamondId, 3L);
            ledger2.add(goldId, 4L);
            ItemStack stack2 = driveWithId(drive2Id);
            StorageFeedback add = StorageBayService.trySetBaySlot(be, 5, stack2);
            List<Object> addPackets = drain(embedded);
            StorageChannelMetaPayload addMeta = last(addPackets, StorageChannelMetaPayload.class);
            boolean addNoDelta = last(addPackets, StorageDeltaPayload.class) == null;
            boolean addFeedResync = feed(client, addPackets);
            boolean clientAfterAddMeta = !addFeedResync && client.phase == StorageClientState.SyncPhase.SYNCED
                    && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                    && client.header.totalCount() == 11L && client.header.typeCount() == 2
                    && client.rows.size() == 2 && client.rows.get(diamondId).count == 9L
                    && client.rows.get(emeraldId).count == 2L && client.localRevision == 1L;
            passed = check(add == StorageFeedback.OK
                            && drive2Id.equals(driveIdOf(be.drives.get(5)))
                            && be.arrayId.equals(data.driveMounts.get(drive2Id))
                            && channel.ledger.driveCount() == 2 && channel.ledger.driveAt(0) == ledger1
                            && channel.ledger.driveAt(5) == ledger2 && channel.ledger.typeCount() == 3
                            && channel.ledger.getCount(diamondId) == 12L
                            && channel.ledger.getCount(emeraldId) == 2L && channel.ledger.getCount(goldId) == 4L
                            && channel.ledger.totalCount() == 18L && channel.ledger.revision() == 2L
                            && addPackets.size() == 1 && addMeta != null && addNoDelta
                            && channelId.equals(addMeta.channelId()) && "bay-notify-chan".equals(addMeta.name())
                            && "ProbeBaySync".equals(addMeta.ownerName()) && !addMeta.publicAccess()
                            && addMeta.installedDrives() == 2 && addMeta.typeCapacity() == 4096
                            && clientAfterAddMeta,
                    passed, "writing the seeded second drive into slot 5 mounts it into the channel ledger (diamond 12, emerald 2, gold 4, total 18, revision 2) and immediately emits exactly one meta payload with 2 drives / capacity 4096; no delta is sent before the tick and the client rows stay at revision 1");

            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> addTickPackets = drain(embedded);
            StorageDeltaPayload addDelta = last(addTickPackets, StorageDeltaPayload.class);
            Map<Integer, Item> addItems = Map.of(diamondId, Items.DIAMOND, goldId, Items.GOLD_INGOT);
            boolean addDeltaOk = deltaMatches(addDelta, subId, 1L, 2L,
                    Map.of(diamondId, 12L, goldId, 4L), addItems);
            boolean addTickResync = feed(client, addTickPackets);
            passed = check(addDeltaOk && addTickPackets.size() == 1 && !addTickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 2L && client.rows.size() == 3
                            && client.rows.get(diamondId).count == 12L
                            && client.rows.get(emeraldId).count == 2L
                            && client.rows.get(goldId).count == 4L
                            && client.rows.get(goldId).descriptor.is(Items.GOLD_INGOT)
                            && client.derivedTypeCount() == 3 && client.derivedTotalCount() == 18L
                            && client.header.installedDrives() == 2 && client.header.typeCapacity() == 4096
                            && viewOrder(client, diamondId, goldId, emeraldId),
                    passed, "the next tick emits one delta base 1 -> 2 with diamond 12 and gold 4; StorageClientState gains the gold row, updates diamond to 12 and shows COUNT_DESC order diamond 12 / gold 4 / emerald 2 with 18 items total");

            // ---------- remove drive 1 from slot 0 while bound ----------
            StorageFeedback remove0 = StorageBayService.trySetBaySlot(be, 0, ItemStack.EMPTY);
            List<Object> remove0Packets = drain(embedded);
            StorageChannelMetaPayload remove0Meta = last(remove0Packets, StorageChannelMetaPayload.class);
            boolean remove0NoDelta = last(remove0Packets, StorageDeltaPayload.class) == null;
            boolean remove0FeedResync = feed(client, remove0Packets);
            boolean clientAfterRemove0Meta = !remove0FeedResync
                    && client.header.installedDrives() == 1 && client.header.typeCapacity() == 2048
                    && client.rows.size() == 3 && client.rows.get(diamondId).count == 12L
                    && client.localRevision == 2L;
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> remove0TickPackets = drain(embedded);
            StorageDeltaPayload remove0Delta = last(remove0TickPackets, StorageDeltaPayload.class);
            Map<Integer, Item> remove0Items = Map.of(diamondId, Items.DIAMOND, goldId, Items.GOLD_INGOT);
            boolean remove0DeltaOk = deltaMatches(remove0Delta, subId, 2L, 3L,
                    Map.of(diamondId, 3L, emeraldId, 0L, goldId, 4L), remove0Items);
            boolean remove0TickResync = feed(client, remove0TickPackets);
            passed = check(remove0 == StorageFeedback.OK && remove0Packets.size() == 1
                            && remove0Meta != null && remove0NoDelta
                            && remove0Meta.installedDrives() == 1 && remove0Meta.typeCapacity() == 2048
                            && clientAfterRemove0Meta
                            && channel.ledger.driveCount() == 1 && channel.ledger.driveAt(0) == null
                            && channel.ledger.driveAt(5) == ledger2
                            && channel.ledger.getCount(diamondId) == 3L && channel.ledger.getCount(emeraldId) == 0L
                            && channel.ledger.getCount(goldId) == 4L && channel.ledger.totalCount() == 7L
                            && channel.ledger.typeCount() == 2 && channel.ledger.revision() == 3L
                            && remove0DeltaOk && remove0TickPackets.size() == 1 && !remove0TickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 3L && client.rows.size() == 2
                            && !client.rows.containsKey(emeraldId)
                            && client.rows.get(diamondId).count == 3L && client.rows.get(goldId).count == 4L
                            && client.derivedTypeCount() == 2 && client.derivedTotalCount() == 7L
                            && client.header.installedDrives() == 1 && client.header.typeCapacity() == 2048
                            && viewOrder(client, goldId, diamondId),
                    passed, "removing drive 1 emits one meta with 1 drive / capacity 2048 immediately, then one delta base 2 -> 3 with diamond 3, gold 4 and a count-0 emerald tombstone; the client drops the emerald row and ends at revision 3 with 7 items in order gold 4 / diamond 3");

            // ---------- remove the second drive: channel empties but stays bound ----------
            StorageFeedback remove5 = StorageBayService.trySetBaySlot(be, 5, ItemStack.EMPTY);
            List<Object> remove5Packets = drain(embedded);
            StorageChannelMetaPayload remove5Meta = last(remove5Packets, StorageChannelMetaPayload.class);
            boolean remove5NoDelta = last(remove5Packets, StorageDeltaPayload.class) == null;
            boolean remove5FeedResync = feed(client, remove5Packets);
            boolean clientAfterRemove5Meta = !remove5FeedResync
                    && client.header.installedDrives() == 0 && client.header.typeCapacity() == 0
                    && client.rows.size() == 2 && client.localRevision == 3L;
            StorageEvents.onServerTick(new ServerTickEvent.Post(() -> true, server));
            List<Object> remove5TickPackets = drain(embedded);
            StorageDeltaPayload remove5Delta = last(remove5TickPackets, StorageDeltaPayload.class);
            boolean remove5DeltaOk = deltaMatches(remove5Delta, subId, 3L, 4L,
                    Map.of(diamondId, 0L, goldId, 0L), Map.of());
            boolean remove5TickResync = feed(client, remove5TickPackets);
            passed = check(remove5 == StorageFeedback.OK && be.drives.get(5).isEmpty()
                            && remove5Packets.size() == 1 && remove5Meta != null && remove5NoDelta
                            && remove5Meta.installedDrives() == 0 && remove5Meta.typeCapacity() == 0
                            && clientAfterRemove5Meta
                            && channel.ledger.driveCount() == 0 && channel.ledger.typeCount() == 0
                            && channel.ledger.totalCount() == 0L && channel.ledger.revision() == 4L
                            && channelId.equals(be.boundChannel) && be.arrayId.equals(channel.boundArray)
                            && remove5DeltaOk && remove5TickPackets.size() == 1 && !remove5TickResync
                            && client.phase == StorageClientState.SyncPhase.SYNCED
                            && client.localRevision == 4L && client.rows.isEmpty() && client.view().isEmpty()
                            && client.derivedTypeCount() == 0 && client.derivedTotalCount() == 0L
                            && client.header.installedDrives() == 0 && client.header.typeCapacity() == 0
                            && client.subscriptionId == subId,
                    passed, "removing the second drive emits meta with 0 drives / capacity 0, then one delta base 3 -> 4 with count-0 tombstones for diamond and gold; the client is SYNCED at revision 4 with no rows and zero derived totals while the channel remains bound to the array");

            LOG.info("[bay-sync-notify-probe] bay change sync notify smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[bay-sync-notify-probe] bay change sync notify smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    sync.unsubscribe(player);
                }
                if (be != null) {
                    manager.onArrayBroken(be);
                }
                level.setBlock(pos, original, 3);
                data.channels.remove(channelId);
                if (drive1Id != null) {
                    data.drives.remove(drive1Id);
                    data.driveMounts.remove(drive1Id);
                }
                if (drive2Id != null) {
                    data.drives.remove(drive2Id);
                    data.driveMounts.remove(drive2Id);
                }
                if (be != null && be.arrayId != null) {
                    UUID cleanupArrayId = be.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, be);
                }
                if (registeredByUuid != null) {
                    registeredByUuid.remove(playerId);
                }
                removePlayerListCache(server, playerId);
                if (embedded != null) {
                    embedded.close();
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[bay-sync-notify-probe] bay change sync notify smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(original));
            } catch (Throwable cleanupFailure) {
                LOG.error("[bay-sync-notify-probe] bay change sync notify smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static boolean feed(StorageClientState client, List<Object> packets) {
        boolean resync = false;
        for (Object packet : packets) {
            if (!(packet instanceof ClientboundCustomPayloadPacket custom)) {
                continue;
            }
            Object payload = custom.payload();
            if (payload instanceof StorageHeaderPayload header) {
                client.resetForHeader(header);
            } else if (payload instanceof StorageWhitelistPayload whitelist) {
                client.onWhitelist(whitelist);
            } else if (payload instanceof StorageSnapshotChunkPayload chunk) {
                resync |= client.onChunk(chunk);
            } else if (payload instanceof StorageSnapshotCompletePayload complete) {
                resync |= client.onComplete(complete);
            } else if (payload instanceof StorageDeltaPayload delta) {
                resync |= client.onDelta(delta);
            } else if (payload instanceof StorageChannelMetaPayload meta) {
                client.onMeta(meta);
            } else if (payload instanceof StorageClosedPayload closed) {
                client.onClosed(closed);
            }
        }
        return resync;
    }

    private static boolean deltaMatches(StorageDeltaPayload delta, int subscriptionId, long base, long revision,
                                        Map<Integer, Long> expectedCounts, Map<Integer, Item> items) {
        if (delta == null || delta.subscriptionId() != subscriptionId
                || delta.baseRevision() != base || delta.revision() != revision
                || delta.deltas().size() != expectedCounts.size()) {
            return false;
        }
        Map<Integer, Long> seen = new LinkedHashMap<>();
        for (DeltaEntry entry : delta.deltas()) {
            int typeId = entry.typeId();
            if (seen.containsKey(typeId) || !expectedCounts.containsKey(typeId)) {
                return false;
            }
            long expected = expectedCounts.get(typeId);
            if (entry.newCount() != expected) {
                return false;
            }
            if (expected == 0L) {
                if (entry.descriptor() != null) {
                    return false;
                }
            } else {
                Item expectedItem = items.get(typeId);
                if (expectedItem == null || entry.descriptor() == null || !entry.descriptor().is(expectedItem)
                        || entry.descriptor().getCount() != 1
                        || entry.descriptor().get(ModDataComponents.DRIVE_ID.get()) != null) {
                    return false;
                }
            }
            seen.put(typeId, expected);
        }
        return seen.equals(expectedCounts);
    }

    private static boolean viewOrder(StorageClientState client, int... expectedTypeIds) {
        List<StorageClientState.Row> view = client.view();
        if (view.size() != expectedTypeIds.length) {
            return false;
        }
        for (int i = 0; i < expectedTypeIds.length; i++) {
            if (view.get(i).typeId != expectedTypeIds[i]) {
                return false;
            }
        }
        return true;
    }

    private static ItemStack driveWithId(UUID id) {
        ItemStack stack = new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get());
        stack.set(ModDataComponents.DRIVE_ID.get(), id);
        return stack;
    }

    private static UUID driveIdOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.get(ModDataComponents.DRIVE_ID.get());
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[bay-sync-notify-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
