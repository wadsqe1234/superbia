package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.Superbia;
import com.superbia.api.PortableReaderApi;
import com.superbia.api.PortableReaderHandle;
import com.superbia.api.PortableReaderSource;
import com.superbia.block.BlackholeReaderBlockEntity;
import com.superbia.block.ReaderRegistrations;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.ReaderBindingService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.StorageTerminalService;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageReaderStatePayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
import java.util.Optional;
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the reader binding service using a fake
 * server player and embedded connection: portable main-hand and inventory readers, external
 * add-on sources, and the wall reader block entity (open, pending subscribe bind, stale-name
 * refresh, missing/inaccessible channel clear, unbind and channel switching guard).
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ReaderBindingRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/reader-probe");
    private ReaderBindingRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-reader-probe-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwner = UUID.nameUUIDFromBytes("superbia-reader-probe-other".getBytes(StandardCharsets.UTF_8));
        UUID channelAId = UUID.randomUUID();
        UUID channelBId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();
        BlockPos readerPos = new BlockPos(440, 140, 430);
        BlockState originalReaderState = level.getBlockState(readerPos);
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        PortableReaderSource externalSource = null;
        try {
            LOG.info("[reader-probe] reader binding smoke begin");
            ChannelRecord channelA = data.createChannel(channelAId, "probe-reader-chan", playerId);
            channelA.mode = AccessMode.PRIVATE;
            ChannelRecord channelB = data.createChannel(channelBId, "other-private", otherOwner);
            channelB.mode = AccessMode.PRIVATE;
            data.knownNames.put(otherOwner, "OtherOwner");

            GameProfile profile = new GameProfile(playerId, "ProbeReader");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));

            ItemStack handReader = new ItemStack(ReaderRegistrations.MOBILE_READER.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, handReader);
            handReader = player.getItemInHand(InteractionHand.MAIN_HAND);

            // ---------- mobile main hand: unbound open ----------
            drain(embedded);
            ReaderBindingService.openFromMobile(player, InteractionHand.MAIN_HAND, handReader);
            List<Object> packets = drain(embedded);
            StorageTerminalMenu menu = terminalMenu(player);
            passed = check(menu != null && menu.readerHand == InteractionHand.MAIN_HAND
                            && menu.readerInventorySlot == -1 && menu.readerPos == null
                            && menu.readerExternalHandle == null && menu.hasReaderSource()
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "mobile unbound open creates a pending main-hand reader menu and sends only the open-screen packet");

            // ---------- pending subscribe to inaccessible private channel ----------
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelBId);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.NO_ACCESS
                            && !manager.sync().isSubscribed(playerId, channelBId)
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !handReader.has(ModDataComponents.READER_CHANNEL.get())
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "pending mobile reader subscribe to an inaccessible channel reports NO_ACCESS without binding");

            // ---------- pending subscribe to owned channel binds ----------
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            StorageReaderStatePayload bindState = last(packets, StorageReaderStatePayload.class);
            StorageHeaderPayload bindHeader = last(packets, StorageHeaderPayload.class);
            passed = check(manager.sync().isSubscribed(playerId, channelAId)
                            && !menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(handReader.get(ModDataComponents.READER_CHANNEL.get()))
                            && "probe-reader-chan".equals(handReader.get(ModDataComponents.READER_CHANNEL_NAME.get()))
                            && bindState != null && channelAId.equals(bindState.channelId())
                            && "probe-reader-chan".equals(bindState.channelName())
                            && bindHeader != null && channelAId.equals(bindHeader.channelId()),
                    passed, "pending subscribe binds the main-hand reader, emits reader state and starts the channel subscription");

            // ---------- bound reader cannot switch to another channel ----------
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelBId);
            packets = drain(embedded);
            passed = check(feedback(packets) == StorageFeedback.INVALID_REQUEST
                            && manager.sync().isSubscribed(playerId, channelAId)
                            && !manager.sync().isSubscribed(playerId, channelBId)
                            && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(handReader.get(ModDataComponents.READER_CHANNEL.get())),
                    passed, "a bound reader menu rejects subscribing to a second channel with INVALID_REQUEST");

            // ---------- unbind ----------
            drain(embedded);
            ReaderBindingService.unbind(player, menu);
            packets = drain(embedded);
            StorageReaderStatePayload unbindState = last(packets, StorageReaderStatePayload.class);
            passed = check(!handReader.has(ModDataComponents.READER_CHANNEL.get())
                            && !handReader.has(ModDataComponents.READER_CHANNEL_NAME.get())
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !manager.sync().isSubscribed(playerId, channelAId)
                            && unbindState != null && unbindState.channelId() == null
                            && "".equals(unbindState.channelName()),
                    passed, "unbind clears both mobile components, resets the menu to pending and emits an empty reader state");

            // ---------- re-bind after unbind ----------
            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            StorageReaderStatePayload rebindState = last(packets, StorageReaderStatePayload.class);
            passed = check(!menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(handReader.get(ModDataComponents.READER_CHANNEL.get()))
                            && "probe-reader-chan".equals(handReader.get(ModDataComponents.READER_CHANNEL_NAME.get()))
                            && manager.sync().isSubscribed(playerId, channelAId)
                            && rebindState != null && channelAId.equals(rebindState.channelId()),
                    passed, "pending menu re-binds the main-hand reader on the next authorized subscribe");

            // ---------- bound open refreshes a stale cached name ----------
            handReader.set(ModDataComponents.READER_CHANNEL_NAME.get(), "stale-name");
            drain(embedded);
            ReaderBindingService.openFromMobile(player, InteractionHand.MAIN_HAND, handReader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            StorageReaderStatePayload boundOpenState = last(packets, StorageReaderStatePayload.class);
            StorageHeaderPayload boundOpenHeader = last(packets, StorageHeaderPayload.class);
            LOG.info("[reader-probe] bound-open diag subscribed={} staleName={} pending={} bound={} state={} header={}",
                    manager.sync().isSubscribed(playerId, channelAId),
                    handReader.get(ModDataComponents.READER_CHANNEL_NAME.get()),
                    menu == null ? "no-menu" : String.valueOf(menu.readerBindingPending),
                    menu == null ? "no-menu" : String.valueOf(menu.readerBoundChannel),
                    boundOpenState != null, boundOpenHeader != null);
            passed = check(menu != null && menu.readerHand == InteractionHand.MAIN_HAND
                            && !menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && "probe-reader-chan".equals(handReader.get(ModDataComponents.READER_CHANNEL_NAME.get()))
                            && manager.sync().isSubscribed(playerId, channelAId)
                            && boundOpenState != null && channelAId.equals(boundOpenState.channelId())
                            && "probe-reader-chan".equals(boundOpenState.channelName())
                            && boundOpenHeader != null && channelAId.equals(boundOpenHeader.channelId())
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null,
                    passed, "bound mobile open refreshes a stale name, subscribes, emits reader state and opens a bound menu");

            // ---------- bound open with missing channel clears components ----------
            handReader.set(ModDataComponents.READER_CHANNEL.get(), missingId);
            handReader.set(ModDataComponents.READER_CHANNEL_NAME.get(), "ghost");
            drain(embedded);
            ReaderBindingService.openFromMobile(player, InteractionHand.MAIN_HAND, handReader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(!handReader.has(ModDataComponents.READER_CHANNEL.get())
                            && !handReader.has(ModDataComponents.READER_CHANNEL_NAME.get())
                            && feedback(packets) == StorageFeedback.CHANNEL_NOT_FOUND
                            && menu != null && menu.readerHand == InteractionHand.MAIN_HAND
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && last(packets, StorageReaderStatePayload.class) == null
                            && !manager.sync().isSubscribed(playerId, missingId),
                    passed, "bound mobile open with a missing channel clears the binding and opens a pending menu with CHANNEL_NOT_FOUND");

            // ---------- bound open with inaccessible channel clears components ----------
            handReader.set(ModDataComponents.READER_CHANNEL.get(), channelBId);
            handReader.set(ModDataComponents.READER_CHANNEL_NAME.get(), "other-private");
            drain(embedded);
            ReaderBindingService.openFromMobile(player, InteractionHand.MAIN_HAND, handReader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(!handReader.has(ModDataComponents.READER_CHANNEL.get())
                            && !handReader.has(ModDataComponents.READER_CHANNEL_NAME.get())
                            && feedback(packets) == StorageFeedback.NO_ACCESS
                            && menu != null && menu.readerHand == InteractionHand.MAIN_HAND
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !manager.sync().isSubscribed(playerId, channelBId),
                    passed, "bound mobile open with an inaccessible channel clears the binding and reports NO_ACCESS");

            // ---------- inventory reader hotkey ----------
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            ItemStack slotReader = new ItemStack(ReaderRegistrations.MOBILE_READER.get());
            player.getInventory().setItem(12, slotReader);
            drain(embedded);
            boolean found = ReaderBindingService.openFromInventory(player);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(found && menu != null && menu.readerHand == null
                            && menu.readerInventorySlot == 12 && menu.readerPos == null
                            && menu.readerExternalHandle == null && menu.readerBindingPending
                            && menu.readerBoundChannel == null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null,
                    passed, "openFromInventory finds an unbound portable reader in slot 12 and opens a pending inventory-reader menu");

            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            ItemStack boundSlotReader = player.getInventory().getItem(12);
            StorageReaderStatePayload slotState = last(packets, StorageReaderStatePayload.class);
            passed = check(!menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(boundSlotReader.get(ModDataComponents.READER_CHANNEL.get()))
                            && "probe-reader-chan".equals(boundSlotReader.get(ModDataComponents.READER_CHANNEL_NAME.get()))
                            && slotState != null && channelAId.equals(slotState.channelId())
                            && manager.sync().isSubscribed(playerId, channelAId),
                    passed, "pending inventory-reader subscribe binds the stack in inventory slot 12");

            // ---------- no reader anywhere ----------
            player.getInventory().setItem(12, ItemStack.EMPTY);
            drain(embedded);
            boolean foundNone = ReaderBindingService.openFromInventory(player);
            passed = check(!foundNone, passed,
                    "openFromInventory returns false when no portable reader exists in the inventory or external sources");

            // ---------- external add-on source handle ----------
            ItemStack[] externalStack = {new ItemStack(ReaderRegistrations.MOBILE_READER.get())};
            boolean[] externalValid = {true};
            int[] commits = {0};
            PortableReaderHandle handle = new PortableReaderHandle() {
                @Override
                public ItemStack stack() {
                    return externalStack[0];
                }

                @Override
                public boolean valid(Player player) {
                    return externalValid[0];
                }

                @Override
                public boolean commit(Player player, ItemStack updatedStack) {
                    externalStack[0] = updatedStack.copy();
                    commits[0]++;
                    return true;
                }
            };
            externalSource = p -> externalValid[0] ? Optional.of(handle) : Optional.empty();
            PortableReaderApi.registerSource(externalSource);
            drain(embedded);
            boolean foundExternal = ReaderBindingService.openFromInventory(player);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(foundExternal && menu != null && menu.readerExternalHandle == handle
                            && menu.readerHand == null && menu.readerInventorySlot == -1
                            && menu.readerPos == null && menu.readerBindingPending
                            && menu.readerBoundChannel == null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "openFromInventory opens a pending menu backed by a registered external reader handle");

            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            StorageReaderStatePayload externalState = last(packets, StorageReaderStatePayload.class);
            passed = check(commits[0] == 1 && !menu.readerBindingPending
                            && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(externalStack[0].get(ModDataComponents.READER_CHANNEL.get()))
                            && "probe-reader-chan".equals(externalStack[0].get(ModDataComponents.READER_CHANNEL_NAME.get()))
                            && externalState != null && channelAId.equals(externalState.channelId())
                            && manager.sync().isSubscribed(playerId, channelAId),
                    passed, "pending external-source subscribe commits a bound stack through the handle");

            drain(embedded);
            ReaderBindingService.unbind(player, menu);
            packets = drain(embedded);
            StorageReaderStatePayload externalUnbind = last(packets, StorageReaderStatePayload.class);
            passed = check(commits[0] == 2
                            && !externalStack[0].has(ModDataComponents.READER_CHANNEL.get())
                            && !externalStack[0].has(ModDataComponents.READER_CHANNEL_NAME.get())
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !manager.sync().isSubscribed(playerId, channelAId)
                            && externalUnbind != null && externalUnbind.channelId() == null
                            && "".equals(externalUnbind.channelName()),
                    passed, "external-source unbind commits a cleared stack through the handle and resets the menu");
            PortableReaderApi.unregisterSource(externalSource);
            externalSource = null;

            // ---------- wall reader block ----------
            level.setBlock(readerPos, ReaderRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(readerPos) instanceof BlackholeReaderBlockEntity reader)) {
                throw new AssertionError("reader block entity not created");
            }
            drain(embedded);
            ReaderBindingService.openFromBlock(player, reader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(menu != null && menu.readerPos != null && menu.readerPos.equals(readerPos)
                            && menu.readerHand == null && menu.readerInventorySlot == -1
                            && menu.readerExternalHandle == null && menu.readerBindingPending
                            && menu.readerBoundChannel == null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "openFromBlock on an unbound wall reader opens a pending menu referencing the reader position");

            drain(embedded);
            StorageTerminalService.handleSubscribe(player, channelAId);
            packets = drain(embedded);
            StorageReaderStatePayload blockState = last(packets, StorageReaderStatePayload.class);
            passed = check(!menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && channelAId.equals(reader.boundChannel)
                            && "probe-reader-chan".equals(reader.boundChannelName)
                            && manager.sync().isSubscribed(playerId, channelAId)
                            && blockState != null && channelAId.equals(blockState.channelId())
                            && "probe-reader-chan".equals(blockState.channelName()),
                    passed, "pending wall-reader subscribe writes the binding into the block entity and emits reader state");

            drain(embedded);
            ReaderBindingService.unbind(player, menu);
            packets = drain(embedded);
            StorageReaderStatePayload blockUnbind = last(packets, StorageReaderStatePayload.class);
            passed = check(reader.boundChannel == null && reader.boundChannelName == null
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !manager.sync().isSubscribed(playerId, channelAId)
                            && blockUnbind != null && blockUnbind.channelId() == null
                            && "".equals(blockUnbind.channelName()),
                    passed, "wall-reader unbind clears the block entity binding and resets the menu to pending");

            reader.setBinding(channelAId, "stale-name");
            drain(embedded);
            ReaderBindingService.openFromBlock(player, reader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            StorageReaderStatePayload blockOpenState = last(packets, StorageReaderStatePayload.class);
            StorageHeaderPayload blockOpenHeader = last(packets, StorageHeaderPayload.class);
            passed = check(menu != null && menu.readerPos != null && menu.readerPos.equals(readerPos)
                            && !menu.readerBindingPending && channelAId.equals(menu.readerBoundChannel)
                            && "probe-reader-chan".equals(reader.boundChannelName)
                            && channelAId.equals(reader.boundChannel)
                            && manager.sync().isSubscribed(playerId, channelAId)
                            && blockOpenState != null && channelAId.equals(blockOpenState.channelId())
                            && blockOpenHeader != null && channelAId.equals(blockOpenHeader.channelId())
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null,
                    passed, "bound wall-reader open refreshes a stale cached name, subscribes and opens a bound menu");

            reader.setBinding(missingId, "ghost");
            drain(embedded);
            ReaderBindingService.openFromBlock(player, reader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(reader.boundChannel == null && reader.boundChannelName == null
                            && feedback(packets) == StorageFeedback.CHANNEL_NOT_FOUND
                            && menu != null && menu.readerPos != null && menu.readerPos.equals(readerPos)
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "bound wall-reader open with a missing channel clears the block entity binding and reports CHANNEL_NOT_FOUND");

            reader.setBinding(channelBId, "other-private");
            drain(embedded);
            ReaderBindingService.openFromBlock(player, reader);
            packets = drain(embedded);
            menu = terminalMenu(player);
            passed = check(reader.boundChannel == null && reader.boundChannelName == null
                            && feedback(packets) == StorageFeedback.NO_ACCESS
                            && menu != null && menu.readerPos != null && menu.readerPos.equals(readerPos)
                            && menu.readerBindingPending && menu.readerBoundChannel == null
                            && !manager.sync().isSubscribed(playerId, channelBId),
                    passed, "bound wall-reader open with an inaccessible channel clears the block entity binding and reports NO_ACCESS");

            LOG.info("[reader-probe] reader binding smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[reader-probe] reader binding smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (externalSource != null) {
                    PortableReaderApi.unregisterSource(externalSource);
                }
                if (player != null) {
                    if (player.containerMenu instanceof StorageTerminalMenu) {
                        player.doCloseContainer();
                    }
                    manager.sync().unsubscribe(player);
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                level.setBlock(readerPos, originalReaderState, 3);
                data.channels.remove(channelAId);
                data.channels.remove(channelBId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[reader-probe] reader binding smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[reader-probe] reader binding smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static StorageTerminalMenu terminalMenu(ServerPlayer player) {
        return player.containerMenu instanceof StorageTerminalMenu menu ? menu : null;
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
        StorageFeedbackPayload payload = last(packets, StorageFeedbackPayload.class);
        return payload == null ? null : StorageFeedback.fromOrdinal(payload.code());
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[reader-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
