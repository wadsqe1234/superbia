package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.storage.StorageBayService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ArrayDriveSlot;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.DriveStats;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;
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
 * Development-only integration-server smoke probe for the multi-drive array breakup and re-placement
 * round trip, driven through real block destruction, the real carried item components and the real
 * block placement component application:
 * <ul>
 *   <li>a bound two-drive array (slot 0: diamond 9 + emerald 2, slot 5: gold 4 + diamond 3) is
 *       destroyed with {@code level.destroyBlock(pos, true)};</li>
 *   <li>the dropped array item carries {@code ARRAY_DRIVES} with both drive stacks at their slots
 *       (ids and refreshed DRIVE_STATS), {@code ARRAY_CHANNEL} and {@code ARRAY_CHANNEL_NAME}: the
 *       channel is released and emptied, both drive claims are freed while the drive ledgers keep
 *       their own counts;</li>
 *   <li>the carried stack is applied to a new array block entity the same way {@code BlockItem.place}
 *       does ({@code applyComponentsFromItemStack}) and the block's {@code setPlacedBy} runs
 *       {@code onArrayPlaced}: the drives land in slots 0 and 5, are re-claimed, DRIVE_STATS are
 *       refreshed, the channel binding is restored on both sides with the same drive ledgers
 *       remounted (diamond 12, emerald 2, gold 4, total 18), the transport components are stripped
 *       from the stack and a bound {@code BayInfoPayload} is sent to the placing player.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArrayBreakPlaceRoundTripRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/array-roundtrip-probe");
    private ArrayBreakPlaceRoundTripRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-array-roundtrip-player".getBytes(StandardCharsets.UTF_8));
        UUID channelId = UUID.randomUUID();
        BlockPos posA = new BlockPos(534, 140, 534);
        BlockPos posB = new BlockPos(538, 140, 534);
        ChunkPos chunk = new ChunkPos(posA.getX() >> 4, posA.getZ() >> 4);
        BlockState originalA = level.getBlockState(posA);
        BlockState originalB = level.getBlockState(posB);
        UUID createdDrive1 = null;
        UUID createdDrive2 = null;
        DriveArrayBlockEntity beB = null;
        EmbeddedChannel embedded = null;
        ServerPlayer player = null;
        boolean nudged = false;
        int passed = 0;
        try {
            LOG.info("[array-roundtrip-probe] array break/place round trip smoke begin at {} -> {}", posA, posB);
            int diamondId = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldId = data.types.intern(new ItemStack(Items.EMERALD));
            int goldId = data.types.intern(new ItemStack(Items.GOLD_INGOT));
            data.knownNames.put(playerId, "ProbeRoundTrip");

            // ---------- build a bound two-drive array ----------
            level.setBlock(posA, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(posA) instanceof DriveArrayBlockEntity beA)) {
                throw new AssertionError("source array block entity not created");
            }
            manager.onArrayLoaded(beA);
            UUID oldArrayId = beA.arrayId;
            StorageFeedback set0 = StorageBayService.trySetBaySlot(beA, 0,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            StorageFeedback set5 = StorageBayService.trySetBaySlot(beA, 5,
                    new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get()));
            UUID drive1 = driveIdOf(beA.drives.get(0));
            UUID drive2 = driveIdOf(beA.drives.get(5));
            createdDrive1 = drive1;
            createdDrive2 = drive2;
            DriveLedger ledger1 = drive1 == null ? null : data.findDrive(drive1);
            DriveLedger ledger2 = drive2 == null ? null : data.findDrive(drive2);
            if (ledger1 == null || ledger2 == null || drive1.equals(drive2)) {
                throw new AssertionError("drive setup failed: set0=" + set0 + " set5=" + set5);
            }
            ledger1.add(diamondId, 9L);
            ledger1.add(emeraldId, 2L);
            ledger2.add(goldId, 4L);
            ledger2.add(diamondId, 3L);
            ChannelRecord channel = data.createChannel(channelId, "trip-chan", playerId);
            channel.mode = AccessMode.PRIVATE;
            StorageFeedback mount = manager.mountChannel(beA, channel);
            passed = check(set0 == StorageFeedback.OK && set5 == StorageFeedback.OK
                            && mount == StorageFeedback.OK && oldArrayId != null
                            && channelId.equals(beA.boundChannel) && oldArrayId.equals(channel.boundArray)
                            && channel.ledger.driveCount() == 2 && channel.ledger.typeCount() == 3
                            && channel.ledger.driveAt(0) == ledger1 && channel.ledger.driveAt(5) == ledger2
                            && channel.ledger.getCount(diamondId) == 12L
                            && channel.ledger.getCount(emeraldId) == 2L && channel.ledger.getCount(goldId) == 4L
                            && channel.ledger.totalCount() == 18L && channel.ledger.revision() == 1L
                            && statsAre(beA.drives.get(0), 2, 11L) && statsAre(beA.drives.get(5), 2, 7L),
                    passed, "source array is bound to trip-chan with drives at slots 0 and 5 merged into diamond 12, emerald 2, gold 4, total 18 at revision 1 and per-stack DRIVE_STATS (2,11)/(2,7)");

            // ---------- destroy the array and capture the real dropped item stack ----------
            nudgeChunkVisibility(level, chunk, FullChunkStatus.ENTITY_TICKING);
            nudged = true;
            discardDrops(level, posA);
            discardDrops(level, posB);
            boolean destroyed = level.destroyBlock(posA, true);
            ItemEntity dropEntity = null;
            for (ItemEntity candidate : dropsNear(level, posA)) {
                if (candidate.getItem().is(DriveArrayRegistrations.ITEM.get())) {
                    dropEntity = candidate;
                }
            }
            if (dropEntity == null) {
                throw new AssertionError("broken array did not drop an array item entity");
            }
            ItemStack carried = dropEntity.getItem().copy();
            discardDrops(level, posA);
            ArrayDriveContents contents = carried.get(ModDataComponents.ARRAY_DRIVES.get());
            ArrayDriveSlot slot0Entry = null;
            ArrayDriveSlot slot5Entry = null;
            if (contents != null) {
                for (ArrayDriveSlot entry : contents.entries()) {
                    if (entry.slot() == 0) {
                        slot0Entry = entry;
                    } else if (entry.slot() == 5) {
                        slot5Entry = entry;
                    }
                }
            }
            passed = check(destroyed && level.getBlockState(posA).isAir() && level.getBlockEntity(posA) == null
                            && carried.is(DriveArrayRegistrations.ITEM.get())
                            && channelId.equals(carried.get(ModDataComponents.ARRAY_CHANNEL.get()))
                            && "trip-chan".equals(carried.get(ModDataComponents.ARRAY_CHANNEL_NAME.get()))
                            && contents != null && contents.entries().size() == 2
                            && slot0Entry != null && slot5Entry != null
                            && drive1.equals(driveIdOf(slot0Entry.stack())) && statsAre(slot0Entry.stack(), 2, 11L)
                            && drive2.equals(driveIdOf(slot5Entry.stack())) && statsAre(slot5Entry.stack(), 2, 7L)
                            && channel.boundArray == null && beA.boundChannel == null
                            && channel.ledger.driveCount() == 0 && channel.ledger.typeCount() == 0
                            && channel.ledger.totalCount() == 0L && channel.ledger.revision() == 3L
                            && data.findDrive(drive1) == ledger1 && ledger1.get(diamondId) == 9L
                            && ledger1.get(emeraldId) == 2L && ledger1.totalCount() == 11L
                            && data.findDrive(drive2) == ledger2 && ledger2.get(goldId) == 4L
                            && ledger2.get(diamondId) == 3L && ledger2.totalCount() == 7L
                            && data.driveMounts.get(drive1) == null && data.driveMounts.get(drive2) == null,
                    passed, "destroyBlock drops one array item carrying both drive stacks at slots 0 and 5 with ids and DRIVE_STATS, ARRAY_CHANNEL and the channel name; the channel is unbound and emptied at revision 3, claims are freed and both drive ledgers keep their own counts");

            // ---------- place the carried stack at a new position like BlockItem.place ----------
            GameProfile profile = new GameProfile(playerId, "ProbeRoundTrip");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(posB.getX() + 0.5D, posB.getY() + 1.0D, posB.getZ() + 0.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            drain(embedded);

            level.setBlock(posB, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(posB) instanceof DriveArrayBlockEntity placed)) {
                throw new AssertionError("placed array block entity not created");
            }
            beB = placed;
            // Same two steps BlockItem.place performs for a block entity item: apply components, then setPlacedBy.
            beB.applyComponentsFromItemStack(carried);
            long revBeforePlace = channel.ledger.revision();
            long metaBeforePlace = channel.metaRevision;
            DriveArrayRegistrations.BLOCK.get().setPlacedBy(level, posB, level.getBlockState(posB), player, carried);
            List<Object> packets = drain(embedded);
            BayInfoPayload bayInfo = last(packets, BayInfoPayload.class);
            UUID newArrayId = beB.arrayId;
            boolean otherSlotsEmpty = true;
            for (int slot = 0; slot < DriveArrayBlockEntity.SLOT_COUNT; slot++) {
                if (slot != 0 && slot != 5 && !beB.drives.get(slot).isEmpty()) {
                    otherSlotsEmpty = false;
                }
            }
            passed = check(beB.initialized && !beB.broken && newArrayId != null && !newArrayId.equals(oldArrayId)
                            && manager.loadedArrays().get(newArrayId) == beB
                            && manager.loadedArrays().get(oldArrayId) == null
                            && drive1.equals(driveIdOf(beB.drives.get(0))) && beB.drives.get(0).getCount() == 1
                            && drive2.equals(driveIdOf(beB.drives.get(5))) && beB.drives.get(5).getCount() == 1
                            && otherSlotsEmpty
                            && newArrayId.equals(data.driveMounts.get(drive1))
                            && newArrayId.equals(data.driveMounts.get(drive2))
                            && statsAre(beB.drives.get(0), 2, 11L) && statsAre(beB.drives.get(5), 2, 7L),
                    passed, "placing the carried item creates a new initialised array with a fresh id, restores both drive stacks into slots 0 and 5, re-claims both ids and refreshes their DRIVE_STATS");

            passed = check(channelId.equals(beB.boundChannel)
                            && newArrayId.equals(channel.boundArray)
                            && channel.ledger.driveCount() == 2 && channel.ledger.typeCount() == 3
                            && channel.ledger.driveAt(0) == ledger1 && channel.ledger.driveAt(5) == ledger2
                            && channel.ledger.getCount(diamondId) == 12L
                            && channel.ledger.getCount(emeraldId) == 2L && channel.ledger.getCount(goldId) == 4L
                            && channel.ledger.totalCount() == 18L
                            && channel.ledger.revision() == revBeforePlace + 1L
                            && channel.metaRevision == metaBeforePlace + 1L
                            && data.findDrive(drive1) == ledger1 && data.findDrive(drive2) == ledger2
                            && ledger1.totalCount() == 11L && ledger2.totalCount() == 7L,
                    passed, "onArrayPlaced re-binds both sides to the same two drive ledgers, remounts them at slots 0 and 5 with diamond 12, emerald 2, gold 4, total 18 and bumps the ledger revision and channel metaRevision by one each");

            passed = check(!carried.has(ModDataComponents.ARRAY_CHANNEL.get())
                            && !carried.has(ModDataComponents.ARRAY_CHANNEL_NAME.get())
                            && !carried.has(ModDataComponents.ARRAY_DRIVES.get())
                            && bayInfo != null && bayInfo.pos() == posB.asLong() && bayInfo.bound()
                            && channelId.equals(bayInfo.channelId()) && "trip-chan".equals(bayInfo.channelName())
                            && "ProbeRoundTrip".equals(bayInfo.ownerName()) && bayInfo.owner()
                            && !bayInfo.publicAccess() && bayInfo.installedDrives() == 2
                            && bayInfo.typeCapacity() == 4096 && bayInfo.typeCount() == 3
                            && bayInfo.totalCount() == 18L && bayInfo.bindable().isEmpty()
                            && channel.ledger.driveCount() == 2 && channel.ledger.totalCount() == 18L,
                    passed, "placement strips ARRAY_DRIVES, ARRAY_CHANNEL and ARRAY_CHANNEL_NAME from the carried stack and sends one bound BayInfoPayload with 2 drives, capacity 4096, 3 types and 18 items");

            LOG.info("[array-roundtrip-probe] array break/place round trip smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[array-roundtrip-probe] array break/place round trip smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                discardDrops(level, posA);
                discardDrops(level, posB);
                if (beB != null) {
                    manager.onArrayBroken(beB);
                }
                level.setBlock(posA, originalA, 3);
                level.setBlock(posB, originalB, 3);
                data.channels.remove(channelId);
                if (createdDrive1 != null) {
                    data.drives.remove(createdDrive1);
                    data.driveMounts.remove(createdDrive1);
                }
                if (createdDrive2 != null) {
                    data.drives.remove(createdDrive2);
                    data.driveMounts.remove(createdDrive2);
                }
                if (beB != null && beB.arrayId != null) {
                    UUID cleanupArrayId = beB.arrayId;
                    data.driveMounts.values().removeIf(cleanupArrayId::equals);
                    manager.loadedArrays().remove(cleanupArrayId, beB);
                }
                removePlayerListCache(server, playerId);
                if (embedded != null) {
                    embedded.close();
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                if (nudged) {
                    nudgeChunkVisibility(level, chunk, FullChunkStatus.INACCESSIBLE);
                }
                LOG.info("[array-roundtrip-probe] array break/place round trip smoke cleanup complete (restoredA={} restoredB={})",
                        level.getBlockState(posA).equals(originalA), level.getBlockState(posB).equals(originalB));
            } catch (Throwable cleanupFailure) {
                LOG.error("[array-roundtrip-probe] array break/place round trip smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static UUID driveIdOf(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack.get(ModDataComponents.DRIVE_ID.get());
    }

    private static boolean statsAre(ItemStack stack, int types, long total) {
        DriveStats stats = stack.get(ModDataComponents.DRIVE_STATS.get());
        return stats != null && stats.usedTypes() == types && stats.totalCount() == total;
    }

    private static List<ItemEntity> dropsNear(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3.0D), Entity::isAlive);
    }

    private static void discardDrops(ServerLevel level, BlockPos pos) {
        dropsNear(level, pos).forEach(ItemEntity::discard);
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

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[array-roundtrip-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
