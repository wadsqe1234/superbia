package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.menu.StorageTerminalRegistrations;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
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
 * Development-only integration-server smoke probe for the storage terminal service using a fake
 * server player backed by an EmbeddedChannel: menu open, channel list, subscribe snapshot packets,
 * cursor deposit/extract, quick withdraw/deposit, management requests and channel deletion.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class TerminalServiceRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/terminal-probe");
    private TerminalServiceRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-terminal-probe-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwner = UUID.nameUUIDFromBytes("superbia-terminal-probe-other".getBytes(StandardCharsets.UTF_8));
        UUID friend = UUID.nameUUIDFromBytes("superbia-terminal-probe-friend".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelBId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        StorageTerminalMenu menu = null;
        try {
            LOG.info("[terminal-probe] terminal service smoke begin");
            ChannelRecord channelA = data.createChannel(channelAId, "probe-terminal", playerId);
            channelA.mode = AccessMode.PRIVATE;
            channelA.whitelist.add(friend);
            DriveLedger ledger = data.getOrCreateDrive(driveId, null);
            if (!channelA.ledger.mount(0, ledger)) {
                throw new AssertionError("probe channel ledger mount failed");
            }
            ChannelRecord channelB = data.createChannel(channelBId, "probe-public", otherOwner);
            channelB.mode = AccessMode.PUBLIC;
            data.knownNames.put(otherOwner, "OtherOwner");
            data.knownNames.put(friend, "FriendOne");

            GameProfile profile = new GameProfile(playerId, "ProbePlayer");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            player.getInventory().setItem(0, new ItemStack(ModItems.PRIDE_TERMINAL.get()));
            passed = check(player.connection != null && player.level() == level
                            && StorageTerminalService.hasTerminal(player),
                    passed, "fake server player, embedded connection and terminal item are ready");

            drain(embedded);
            StorageTerminalService.openTerminal(player);
            List<Object> packets = drain(embedded);
            if (player.containerMenu instanceof StorageTerminalMenu openedMenu) {
                menu = openedMenu;
            }
            ClientboundOpenScreenPacket openPacket = findPacket(packets, ClientboundOpenScreenPacket.class);
            passed = check(menu != null && menu.slots.size() == StorageTerminalMenu.TOTAL_SLOTS
                            && openPacket != null
                            && openPacket.getType() == StorageTerminalRegistrations.STORAGE_TERMINAL.get()
                            && openPacket.getContainerId() == menu.containerId
                            && "ProbePlayer".equals(data.knownNames.get(playerId)),
                    passed, "openTerminal sends the menu open packet, installs the 36-slot menu and records the player name");

            drain(embedded);
            StorageTerminalService.handleChannelListRequest(player, 42);
            packets = drain(embedded);
            StorageChannelListPayload list = findPayload(packets, StorageChannelListPayload.class);
            ChannelSummary rowA = null;
            ChannelSummary rowB = null;
            int rowAIndex = -1;
            int rowBIndex = -1;
            if (list != null) {
                for (int i = 0; i < list.channels().size(); i++) {
                    ChannelSummary row = list.channels().get(i);
                    if (channelAId.equals(row.id())) {
                        rowA = row;
                        rowAIndex = i;
                    } else if (channelBId.equals(row.id())) {
                        rowB = row;
                        rowBIndex = i;
                    }
                }
            }
            passed = check(list != null && list.requestId() == 42 && rowA != null && rowB != null
                            && rowAIndex < rowBIndex
                            && "probe-terminal".equals(rowA.name())
                            && playerId.equals(rowA.ownerId())
                            && "ProbePlayer".equals(rowA.ownerName())
                            && !rowA.publicAccess() && rowA.canManage() && !rowA.bound()
                            && rowA.installedDrives() == 1 && rowA.typeCapacity() == 2048
                            && rowA.typeCount() == 0 && rowA.totalCount() == 0L
                            && "probe-public".equals(rowB.name())
                            && "OtherOwner".equals(rowB.ownerName())
                            && rowB.publicAccess() && !rowB.canManage()
                            && rowB.installedDrives() == 0 && rowB.typeCapacity() == 0,
                    passed, "channel list packet contains owner-first rows with access, manage, drive and capacity facts");

            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            StorageHeaderPayload header = findPayload(packets, StorageHeaderPayload.class);
            StorageWhitelistPayload whitelist = findPayload(packets, StorageWhitelistPayload.class);
            StorageSnapshotCompletePayload complete = findPayload(packets, StorageSnapshotCompletePayload.class);
            int subscriptionId = manager.sync().subscriptionIdOf(playerId);
            passed = check(manager.sync().isSubscribed(playerId, channelAId) && subscriptionId != 0
                            && header != null && header.subscriptionId() == subscriptionId
                            && channelAId.equals(header.channelId())
                            && "probe-terminal".equals(header.name())
                            && playerId.equals(header.ownerId())
                            && "ProbePlayer".equals(header.ownerName())
                            && !header.publicAccess() && header.canManage()
                            && header.installedDrives() == 1 && header.typeCapacity() == 2048
                            && header.typeCount() == 0 && header.totalCount() == 0L
                            && header.revision() == channelA.ledger.revision()
                            && header.revision() == 1L,
                    passed, "subscribe emits the header with channel identity, owner name, drives, capacity and anchor revision");
            passed = check(whitelist != null && channelAId.equals(whitelist.channelId())
                            && whitelist.entries().size() == 1
                            && friend.equals(whitelist.entries().get(0).id())
                            && "FriendOne".equals(whitelist.entries().get(0).name())
                            && complete != null && complete.subscriptionId() == subscriptionId
                            && complete.totalEntries() == 0
                            && complete.revision() == channelA.ledger.revision(),
                    passed, "subscribe sends the owner whitelist with cached names and a snapshot-complete packet");

            drain(embedded);
            menu.setCarried(new ItemStack(Items.DIAMOND, 10));
            StorageTerminalService.handleDeposit(player, channelAId, false);
            packets = drain(embedded);
            int diamondType = data.types.find(new ItemStack(Items.DIAMOND));
            passed = check(diamondType >= 0 && menu.getCarried().isEmpty()
                            && channelA.ledger.getCount(diamondType) == 10L
                            && channelA.ledger.totalCount() == 10L
                            && last(packets, StorageFeedbackPayload.class) != null
                            && StorageFeedback.fromOrdinal(last(packets, StorageFeedbackPayload.class).code())
                                    == StorageFeedback.OK,
                    passed, "cursor deposit moves the whole stack into the ledger and reports OK");

            drain(embedded);
            menu.setCarried(new ItemStack(Items.EMERALD, 3));
            StorageTerminalService.handleDeposit(player, channelAId, true);
            packets = drain(embedded);
            int emeraldType = data.types.find(new ItemStack(Items.EMERALD));
            passed = check(emeraldType >= 0
                            && menu.getCarried().is(Items.EMERALD) && menu.getCarried().getCount() == 2
                            && channelA.ledger.getCount(emeraldType) == 1L
                            && channelA.ledger.totalCount() == 11L
                            && feedback(packets) == StorageFeedback.OK,
                    passed, "single deposit moves one item and leaves the rest on the cursor");

            drain(embedded);
            menu.setCarried(new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 2));
            StorageTerminalService.handleDeposit(player, channelAId, false);
            packets = drain(embedded);
            passed = check(menu.getCarried().is(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get())
                            && menu.getCarried().getCount() == 2
                            && channelA.ledger.totalCount() == 11L
                            && feedback(packets) == StorageFeedback.NOT_STORABLE,
                    passed, "black-hole drives are rejected from cursor deposit with NOT_STORABLE");

            drain(embedded);
            menu.setCarried(ItemStack.EMPTY);
            StorageTerminalService.handleDeposit(player, channelAId, false);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.NOTHING_HELD
                            && channelA.ledger.totalCount() == 11L,
                    passed, "empty cursor deposit reports NOTHING_HELD and does not mutate the ledger");

            drain(embedded);
            StorageTerminalService.handleExtract(player, channelAId, diamondType, 4);
            packets = drain(embedded);
            passed = check(menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 4
                            && channelA.ledger.getCount(diamondType) == 6L
                            && channelA.ledger.totalCount() == 7L
                            && feedback(packets) == StorageFeedback.OK,
                    passed, "extract places the requested amount onto the empty cursor and debits the ledger");

            drain(embedded);
            menu.setCarried(new ItemStack(Items.STONE, 1));
            StorageTerminalService.handleExtract(player, channelAId, diamondType, 2);
            packets = drain(embedded);
            passed = check(menu.getCarried().is(Items.STONE) && menu.getCarried().getCount() == 1
                            && channelA.ledger.getCount(diamondType) == 6L
                            && channelA.ledger.totalCount() == 7L
                            && feedback(packets) == StorageFeedback.CURSOR_BLOCKED,
                    passed, "extract with a mismatched cursor stack reports CURSOR_BLOCKED without debiting");

            drain(embedded);
            menu.setCarried(ItemStack.EMPTY);
            StorageTerminalService.handleExtract(player, channelAId, diamondType,
                    StorageTerminalService.MAX_EXTRACT_AMOUNT + 1);
            List<Object> overMaxPackets = drain(embedded);
            StorageTerminalService.handleExtract(player, channelAId, 9999, 1);
            List<Object> badTypePackets = drain(embedded);
            passed = check(feedback(overMaxPackets) == StorageFeedback.INVALID_REQUEST
                            && feedback(badTypePackets) == StorageFeedback.INVALID_REQUEST
                            && channelA.ledger.totalCount() == 7L && menu.getCarried().isEmpty(),
                    passed, "extract rejects amounts above MAX_EXTRACT_AMOUNT and unknown type ids with INVALID_REQUEST");

            drain(embedded);
            StorageTerminalService.handleQuickWithdraw(player, channelAId, diamondType);
            packets = drain(embedded);
            passed = check(inventoryCount(player, Items.DIAMOND) == 6
                            && channelA.ledger.getCount(diamondType) == 0L
                            && channelA.ledger.totalCount() == 1L
                            && feedback(packets) == StorageFeedback.OK,
                    passed, "quick withdraw moves a full available stack into the player inventory without touching the cursor");

            NonNullListRef:
            {
                var items = player.getInventory().getNonEquipmentItems();
                for (int i = 0; i < items.size(); i++) {
                    items.set(i, new ItemStack(Items.STONE, 64));
                }
            }
            drain(embedded);
            StorageTerminalService.handleQuickWithdraw(player, channelAId, emeraldType);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.INVENTORY_FULL
                            && channelA.ledger.getCount(emeraldType) == 1L
                            && channelA.ledger.totalCount() == 1L
                            && inventoryCount(player, Items.EMERALD) == 0,
                    passed, "quick withdraw fails atomically with INVENTORY_FULL when the inventory has no space");

            player.getInventory().setItem(5, new ItemStack(Items.IRON_INGOT, 20));
            drain(embedded);
            StorageTerminalService.handleQuickDeposit(player, channelAId, 5);
            List<Object> quickDepositPackets = drain(embedded);
            int ironType = data.types.find(new ItemStack(Items.IRON_INGOT));
            passed = check(ironType >= 0 && player.getInventory().getItem(5).isEmpty()
                            && channelA.ledger.getCount(ironType) == 20L
                            && channelA.ledger.totalCount() == 21L
                            && feedback(quickDepositPackets) == StorageFeedback.OK,
                    passed, "quick deposit moves an inventory slot stack into the ledger and clears the slot");

            player.getInventory().setItem(6, ItemStack.EMPTY);
            player.getInventory().setItem(7, new ItemStack(ModItems.ARTIFICIAL_BLACKHOLE_DRIVE.get(), 2));
            drain(embedded);
            StorageTerminalService.handleQuickDeposit(player, channelAId, 6);
            List<Object> emptySlotPackets = drain(embedded);
            StorageTerminalService.handleQuickDeposit(player, channelAId, 7);
            List<Object> driveSlotPackets = drain(embedded);
            passed = check(feedback(emptySlotPackets) == StorageFeedback.NOTHING_HELD
                            && feedback(driveSlotPackets) == StorageFeedback.NOT_STORABLE
                            && player.getInventory().getItem(7).getCount() == 2
                            && channelA.ledger.totalCount() == 21L,
                    passed, "quick deposit reports NOTHING_HELD for an empty slot and NOT_STORABLE for a drive stack");

            drain(embedded);
            StorageTerminalService.handleManageInfoRequest(player, channelAId);
            packets = drain(embedded);
            StorageChannelMetaPayload manageMeta = last(packets, StorageChannelMetaPayload.class);
            StorageWhitelistPayload manageWhitelist = last(packets, StorageWhitelistPayload.class);
            passed = check(manageMeta != null && channelAId.equals(manageMeta.channelId())
                            && "probe-terminal".equals(manageMeta.name())
                            && "ProbePlayer".equals(manageMeta.ownerName())
                            && !manageMeta.publicAccess()
                            && manageMeta.installedDrives() == 1 && manageMeta.typeCapacity() == 2048
                            && manageWhitelist != null && channelAId.equals(manageWhitelist.channelId())
                            && manageWhitelist.entries().size() == 1
                            && friend.equals(manageWhitelist.entries().get(0).id())
                            && "FriendOne".equals(manageWhitelist.entries().get(0).name()),
                    passed, "manage info request sends channel metadata and whitelist entries with cached names");

            drain(embedded);
            StorageTerminalService.handleManageInfoRequest(player, channelBId);
            packets = drain(embedded);
            StorageTerminalService.handleDeleteChannel(player, channelBId);
            List<Object> deleteOtherPackets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.NOT_OWNER
                            && feedback(deleteOtherPackets) == StorageFeedback.NOT_OWNER
                            && data.findChannel(channelBId) != null,
                    passed, "non-owner manage info and delete requests are rejected with NOT_OWNER");

            drain(embedded);
            StorageTerminalService.handleRename(player, channelAId, "  renamed-chan  ");
            packets = drain(embedded);
            StorageChannelMetaPayload renameMeta = last(packets, StorageChannelMetaPayload.class);
            boolean renameOk = "renamed-chan".equals(channelA.name) && channelA.metaRevision == 1L
                    && feedback(packets) == StorageFeedback.OK
                    && renameMeta != null && "renamed-chan".equals(renameMeta.name())
                    && "ProbePlayer".equals(renameMeta.ownerName())
                    && !renameMeta.publicAccess()
                    && renameMeta.installedDrives() == 1 && renameMeta.typeCapacity() == 2048;
            drain(embedded);
            StorageTerminalService.handleRename(player, channelAId, "   ");
            List<Object> invalidRenamePackets = drain(embedded);
            passed = check(renameOk && feedback(invalidRenamePackets) == StorageFeedback.NAME_INVALID
                            && "renamed-chan".equals(channelA.name) && channelA.metaRevision == 1L,
                    passed, "rename trims a valid name, bumps meta revision and sends metadata; blank name is rejected");

            drain(embedded);
            StorageTerminalService.handleSetAccessMode(player, channelAId, true);
            List<Object> publicPackets = drain(embedded);
            StorageChannelMetaPayload publicMeta = last(publicPackets, StorageChannelMetaPayload.class);
            boolean publicOk = channelA.mode == AccessMode.PUBLIC && channelA.metaRevision == 2L
                    && feedback(publicPackets) == StorageFeedback.OK
                    && publicMeta != null && publicMeta.publicAccess();
            drain(embedded);
            StorageTerminalService.handleSetAccessMode(player, channelAId, false);
            List<Object> privatePackets = drain(embedded);
            StorageChannelMetaPayload privateMeta = last(privatePackets, StorageChannelMetaPayload.class);
            boolean privateOk = channelA.mode == AccessMode.PRIVATE && channelA.metaRevision == 3L
                    && feedback(privatePackets) == StorageFeedback.OK
                    && privateMeta != null && !privateMeta.publicAccess();
            passed = check(publicOk && privateOk && channelA.whitelist.contains(friend),
                    passed, "access mode toggles between PUBLIC and PRIVATE with meta revision bumps and preserved whitelist");

            drain(embedded);
            StorageTerminalService.handleWhitelistRemove(player, channelAId, friend);
            List<Object> whitelistRemovePackets = drain(embedded);
            StorageWhitelistPayload afterRemove = last(whitelistRemovePackets, StorageWhitelistPayload.class);
            boolean removeOk = !channelA.whitelist.contains(friend) && channelA.metaRevision == 4L
                    && feedback(whitelistRemovePackets) == StorageFeedback.OK
                    && afterRemove != null && afterRemove.entries().isEmpty();
            drain(embedded);
            StorageTerminalService.handleWhitelistRemove(player, channelAId, UUID.randomUUID());
            List<Object> removeMissingPackets = drain(embedded);
            passed = check(removeOk && feedback(removeMissingPackets) == StorageFeedback.OK
                            && channelA.metaRevision == 4L,
                    passed, "whitelist removal drops the entry, bumps meta revision and is idempotent for unknown ids");

            drain(embedded);
            StorageTerminalService.handleDeleteChannel(player, channelAId);
            packets = drain(embedded);
            passed = check(data.findChannel(channelAId) == null
                            && feedback(packets) == StorageFeedback.OK
                            && !manager.sync().isSubscribed(playerId, channelAId),
                    passed, "owner channel deletion removes the record, reports OK and drops the subscription");

            LOG.info("[terminal-probe] terminal service smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[terminal-probe] terminal service smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (player != null) {
                    if (menu != null && player.containerMenu == menu) {
                        player.doCloseContainer();
                    }
                    manager.sync().unsubscribe(player);
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                data.channels.remove(channelAId);
                data.channels.remove(channelBId);
                data.drives.remove(driveId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[terminal-probe] terminal service smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[terminal-probe] terminal service smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static int inventoryCount(ServerPlayer player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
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
                // Dev-only hygiene: cached fake-player trackers are harmless for the probe run.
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

    private static <T> T findPayload(List<Object> packets, Class<T> type) {
        T found = null;
        for (Object packet : packets) {
            if (packet instanceof ClientboundCustomPayloadPacket custom
                    && type.isInstance(custom.payload())) {
                found = type.cast(custom.payload());
            }
        }
        return found;
    }

    private static <T> T last(List<Object> packets, Class<T> type) {
        return findPayload(packets, type);
    }

    private static <T> T findPacket(List<Object> packets, Class<T> type) {
        T found = null;
        for (Object packet : packets) {
            if (type.isInstance(packet)) {
                found = type.cast(packet);
            }
        }
        return found;
    }

    private static StorageFeedback feedback(List<Object> packets) {
        StorageFeedbackPayload payload = findPayload(packets, StorageFeedbackPayload.class);
        return payload == null ? null : StorageFeedback.fromOrdinal(payload.code());
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[terminal-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
