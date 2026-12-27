package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.Superbia;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.storage.StorageInterfaceService;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.DriveLedger;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import java.util.UUID;

/**
 * Development-only integration-server smoke probe for the interface binding whose channel still
 * exists but whose {@code boundBy} player lost access. A real interface block entity at a temporary
 * position is driven through the production menu gate ({@code handleBind/handleUnbind}) and its
 * public service entry {@code StorageInterfaceService.tick(be, manager)}, while a fake server player
 * holds the interface menu and receives the real feedback/info payloads:
 * <ul>
 *   <li>an active public binding transfers buffered items on tick;</li>
 *   <li>switching the channel to private without whitelist makes the binding stale on tick: no
 *       transfer, cached validity flips false, infoVersion bumps, info reports bound=false stale=true
 *       with the channel id/name and bindable candidates;</li>
 *   <li>a channel rename while stale still refreshes the cached binding name and bumps infoVersion;</li>
 *   <li>binding over the stale binding replaces it with another accessible channel and returns OK;</li>
 *   <li>restoring public access and rebinding lets ticking transfer again;</li>
 *   <li>removing the whitelist on a private channel makes it stale again, and unbinding such a stale
 *       binding clears it with OK while info falls back to the unbound shape;</li>
 *   <li>binding explicitly to the inaccessible private channel returns NO_ACCESS and leaves the
 *       interface unbound.</li>
 * </ul>
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class InterfaceStaleAccessRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/interface-stale-probe");
    private InterfaceStaleAccessRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-interface-stale-player".getBytes(StandardCharsets.UTF_8));
        UUID otherOwnerId = UUID.nameUUIDFromBytes("superbia-interface-stale-owner".getBytes(StandardCharsets.UTF_8));
        UUID channelPId = UUID.randomUUID();
        UUID channelQId = UUID.randomUUID();
        UUID drivePId = UUID.randomUUID();
        BlockPos pos = new BlockPos(478, 140, 478);
        BlockState originalState = level.getBlockState(pos);
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        BlackholeInterfaceBlockEntity be = null;
        try {
            LOG.info("[interface-stale-probe] interface stale access smoke begin at {}", pos);
            ChannelRecord channelP = data.createChannel(channelPId, "stale-chan", otherOwnerId);
            channelP.mode = AccessMode.PUBLIC;
            DriveLedger driveP = data.getOrCreateDrive(drivePId, null);
            int diamondType = data.types.intern(new ItemStack(Items.DIAMOND));
            int emeraldType = data.types.intern(new ItemStack(Items.EMERALD));
            driveP.add(diamondType, 10L);
            driveP.add(emeraldType, 5L);
            if (!channelP.ledger.mount(0, driveP)) {
                throw new AssertionError("interface stale probe channel mount failed");
            }
            ChannelRecord channelQ = data.createChannel(channelQId, "rebind-chan", playerId);
            channelQ.mode = AccessMode.PUBLIC;
            data.knownNames.put(playerId, "ProbeStale");
            data.knownNames.put(otherOwnerId, "StaleOwner");

            GameProfile profile = new GameProfile(playerId, "ProbeStale");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(480.5D, 140.5D, 478.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));

            level.setBlock(pos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(pos) instanceof BlackholeInterfaceBlockEntity blockEntity)) {
                throw new AssertionError("interface block entity not created");
            }
            be = blockEntity;
            long packedPos = pos.asLong();
            boolean ownerless = be.owner == null;
            drain(embedded);
            player.openMenu(be);
            List<Object> openPackets = drain(embedded);
            ClientboundOpenScreenPacket openPacket = lastPacket(openPackets, ClientboundOpenScreenPacket.class);
            BlackholeInterfaceMenu menu = player.containerMenu instanceof BlackholeInterfaceMenu m ? m : null;
            StorageFeedback claimMode = StorageInterfaceService.setMode(player, be,
                    BlackholeInterfaceBlockEntity.MODE_INSERT);
            StorageFeedback claimPickup = StorageInterfaceService.setAutoPickup(player, be, true);
            passed = check(ownerless && be.getBlockPos().equals(pos)
                            && menu != null && menu.pos().equals(pos) && menu.be() == be
                            && openPacket != null && openPacket.getType() == InterfaceRegistrations.MENU.get()
                            && claimMode == StorageFeedback.OK && claimPickup == StorageFeedback.OK
                            && playerId.equals(be.owner) && be.mode == BlackholeInterfaceBlockEntity.MODE_INSERT
                            && be.autoPickup && be.boundChannel == null && be.boundBy == null
                            && !be.lastBindingActive && !be.isRemoved()
                            && channelP.ledger.typeCount() == 2 && channelP.ledger.totalCount() == 15L
                            && channelP.ledger.revision() == 1L && channelP.ledger.getCount(diamondType) == 10L
                            && channelP.ledger.getCount(emeraldType) == 5L
                            && channelQ.isPublic() && playerId.equals(channelQ.owner) && channelQ.ledger.typeCount() == 0,
                    passed, "a fresh interface block entity is placed and opened, MODE_INSERT ownership and auto-pickup are claimed, and the two channels are ready");

            // ---------- active public binding ticks items into the channel ----------
            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelPId);
            List<Object> bindPackets = drain(embedded);
            InterfaceInfoPayload info = last(bindPackets, InterfaceInfoPayload.class);
            passed = check(feedback(bindPackets) == StorageFeedback.OK
                            && channelPId.equals(be.boundChannel) && "stale-chan".equals(be.boundChannelName)
                            && playerId.equals(be.boundBy) && be.lastBindingActive
                            && info != null && info.bound() && !info.stale()
                            && channelPId.equals(info.channelId()) && "stale-chan".equals(info.channelName())
                            && info.canConfigure() && info.bindable().isEmpty()
                            && info.mode() == BlackholeInterfaceBlockEntity.MODE_INSERT && info.autoPickup(),
                    passed, "binding to the public channel is accepted and reports a non-stale active binding with no bindable candidates");

            be.items.set(0, new ItemStack(Items.DIAMOND, 4));
            long versionBeforeActiveTick = be.infoVersion();
            StorageInterfaceService.tick(be, manager);
            info = StorageInterfaceService.buildInfo(player, be);
            passed = check(channelP.ledger.getCount(diamondType) == 14L
                            && channelP.ledger.getCount(emeraldType) == 5L
                            && channelP.ledger.totalCount() == 19L && channelP.ledger.revision() == 2L
                            && be.items.get(0).isEmpty() && be.lastBindingActive
                            && be.infoVersion() == versionBeforeActiveTick
                            && info.bound() && !info.stale() && channelPId.equals(info.channelId())
                            && "stale-chan".equals(info.channelName()),
                    passed, "an active tick moves the buffered four diamonds into the channel ledger with a revision bump and keeps the binding active");

            // ---------- mode switch to private without whitelist makes the binding stale ----------
            channelP.mode = AccessMode.PRIVATE;
            be.items.set(1, new ItemStack(Items.EMERALD, 3));
            long versionBeforeRevoke = be.infoVersion();
            StorageInterfaceService.tick(be, manager);
            info = StorageInterfaceService.buildInfo(player, be);
            boolean revokeBindableOk = info.bindable().size() == 1
                    && channelQId.equals(info.bindable().get(0).id());
            passed = check(!be.lastBindingActive && be.infoVersion() > versionBeforeRevoke
                            && channelP.ledger.getCount(diamondType) == 14L
                            && channelP.ledger.getCount(emeraldType) == 5L
                            && channelP.ledger.totalCount() == 19L && channelP.ledger.revision() == 2L
                            && be.items.get(1).is(Items.EMERALD) && be.items.get(1).getCount() == 3
                            && !info.bound() && info.stale() && info.canConfigure()
                            && channelPId.equals(info.channelId()) && "stale-chan".equals(info.channelName())
                            && revokeBindableOk,
                    passed, "switching the bound channel to private without whitelist makes the tick flip lastBindingActive false, bump infoVersion and skip the buffered emerald transfer while info reports stale with only the owned channel bindable");

            // ---------- rename while stale refreshes the cached name ----------
            channelP.name = "stale-ghost";
            long versionBeforeRename = be.infoVersion();
            StorageInterfaceService.tick(be, manager);
            info = StorageInterfaceService.buildInfo(player, be);
            passed = check("stale-ghost".equals(be.boundChannelName) && be.infoVersion() > versionBeforeRename
                            && !be.lastBindingActive
                            && channelP.ledger.totalCount() == 19L && channelP.ledger.revision() == 2L
                            && be.items.get(1).is(Items.EMERALD) && be.items.get(1).getCount() == 3
                            && !info.bound() && info.stale()
                            && channelPId.equals(info.channelId()) && "stale-ghost".equals(info.channelName())
                            && info.bindable().size() == 1 && channelQId.equals(info.bindable().get(0).id()),
                    passed, "a channel rename is cached on the stale binding by the tick, bumps infoVersion and is reported as the stale channel name without any transfer");

            // ---------- binding over the stale binding to another accessible channel ----------
            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelQId);
            List<Object> rebindPackets = drain(embedded);
            info = last(rebindPackets, InterfaceInfoPayload.class);
            passed = check(feedback(rebindPackets) == StorageFeedback.OK
                            && channelQId.equals(be.boundChannel) && "rebind-chan".equals(be.boundChannelName)
                            && playerId.equals(be.boundBy) && be.lastBindingActive
                            && info != null && info.bound() && !info.stale()
                            && channelQId.equals(info.channelId()) && "rebind-chan".equals(info.channelName())
                            && info.bindable().isEmpty()
                            && channelQ.ledger.typeCount() == 0 && channelQ.ledger.totalCount() == 0L
                            && be.items.get(1).is(Items.EMERALD) && be.items.get(1).getCount() == 3
                            && channelP.ledger.totalCount() == 19L && channelP.ledger.revision() == 2L,
                    passed, "binding over the stale binding replaces it with the owned channel, reports OK and a fresh active info, and leaves buffers and ledgers untouched");

            // ---------- restoring access and rebinding lets ticks transfer again ----------
            channelP.mode = AccessMode.PUBLIC;
            drain(embedded);
            StorageInterfaceService.handleUnbind(player, packedPos);
            List<Object> unbindQPackets = drain(embedded);
            boolean qCleared = feedback(unbindQPackets) == StorageFeedback.OK
                    && be.boundChannel == null && be.boundBy == null
                    && be.boundChannelName != null && be.boundChannelName.isEmpty() && !be.lastBindingActive;
            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelPId);
            List<Object> rebindPPackets = drain(embedded);
            info = last(rebindPPackets, InterfaceInfoPayload.class);
            boolean rebindActive = feedback(rebindPPackets) == StorageFeedback.OK
                    && channelPId.equals(be.boundChannel) && "stale-ghost".equals(be.boundChannelName)
                    && playerId.equals(be.boundBy) && be.lastBindingActive
                    && info != null && info.bound() && !info.stale()
                    && channelPId.equals(info.channelId()) && "stale-ghost".equals(info.channelName());
            StorageInterfaceService.tick(be, manager);
            info = StorageInterfaceService.buildInfo(player, be);
            passed = check(qCleared && rebindActive
                            && channelP.ledger.getCount(emeraldType) == 8L
                            && channelP.ledger.getCount(diamondType) == 14L
                            && channelP.ledger.totalCount() == 22L && channelP.ledger.revision() == 3L
                            && be.items.get(1).isEmpty() && be.lastBindingActive
                            && info.bound() && !info.stale() && "stale-ghost".equals(info.channelName()),
                    passed, "after unbinding the owned channel and restoring public access, rebinding to the renamed channel lets one tick move the three emeralds and reach total 22 at revision 3");

            // ---------- private + whitelist is accessible again; removing the whitelist makes it stale ----------
            channelP.mode = AccessMode.PRIVATE;
            channelP.whitelist.add(playerId);
            StorageInterfaceService.tick(be, manager);
            boolean whitelistedActive = be.lastBindingActive
                    && channelP.ledger.totalCount() == 22L && channelP.ledger.revision() == 3L;
            channelP.whitelist.remove(playerId);
            be.items.set(0, new ItemStack(Items.DIAMOND, 5));
            long versionBeforeWhitelistRemoval = be.infoVersion();
            StorageInterfaceService.tick(be, manager);
            info = StorageInterfaceService.buildInfo(player, be);
            passed = check(whitelistedActive && !be.lastBindingActive
                            && be.infoVersion() > versionBeforeWhitelistRemoval
                            && channelP.ledger.getCount(diamondType) == 14L
                            && channelP.ledger.getCount(emeraldType) == 8L
                            && channelP.ledger.totalCount() == 22L && channelP.ledger.revision() == 3L
                            && be.items.get(0).is(Items.DIAMOND) && be.items.get(0).getCount() == 5
                            && !info.bound() && info.stale() && info.canConfigure()
                            && channelPId.equals(info.channelId()) && "stale-ghost".equals(info.channelName())
                            && info.bindable().size() == 1 && channelQId.equals(info.bindable().get(0).id()),
                    passed, "a private channel whitelisting the bound player is active on tick, and removing that whitelist entry makes the binding stale, bumps infoVersion and skips the five buffered diamonds");

            // ---------- unbinding a stale binding whose channel still exists ----------
            drain(embedded);
            StorageInterfaceService.handleUnbind(player, packedPos);
            List<Object> staleUnbindPackets = drain(embedded);
            InterfaceInfoPayload staleUnbindInfo = last(staleUnbindPackets, InterfaceInfoPayload.class);
            boolean staleUnbindCleared = feedback(staleUnbindPackets) == StorageFeedback.OK
                    && be.boundChannel == null && be.boundBy == null
                    && be.boundChannelName != null && be.boundChannelName.isEmpty() && !be.lastBindingActive
                    && staleUnbindInfo != null && !staleUnbindInfo.bound() && !staleUnbindInfo.stale()
                    && InterfaceInfoPayload.ZERO_UUID.equals(staleUnbindInfo.channelId())
                    && "".equals(staleUnbindInfo.channelName()) && staleUnbindInfo.canConfigure()
                    && staleUnbindInfo.bindable().size() == 1
                    && channelQId.equals(staleUnbindInfo.bindable().get(0).id());
            StorageInterfaceService.tick(be, manager);
            passed = check(staleUnbindCleared
                            && channelP.ledger.getCount(diamondType) == 14L
                            && channelP.ledger.totalCount() == 22L && channelP.ledger.revision() == 3L
                            && be.items.get(0).is(Items.DIAMOND) && be.items.get(0).getCount() == 5
                            && !be.lastBindingActive,
                    passed, "unbinding a stale binding whose channel still exists returns OK, clears every binding field and the info falls back to the unbound shape with the accessible channel bindable, and a later tick transfers nothing");

            // ---------- explicit bind to the inaccessible private channel is rejected ----------
            drain(embedded);
            StorageInterfaceService.handleBind(player, packedPos, channelPId);
            List<Object> deniedPackets = drain(embedded);
            InterfaceInfoPayload deniedInfo = last(deniedPackets, InterfaceInfoPayload.class);
            passed = check(feedback(deniedPackets) == StorageFeedback.NO_ACCESS
                            && be.boundChannel == null && be.boundBy == null
                            && be.boundChannelName != null && be.boundChannelName.isEmpty()
                            && !be.lastBindingActive
                            && deniedInfo != null && !deniedInfo.bound() && !deniedInfo.stale()
                            && InterfaceInfoPayload.ZERO_UUID.equals(deniedInfo.channelId())
                            && deniedInfo.bindable().size() == 1
                            && channelQId.equals(deniedInfo.bindable().get(0).id()),
                    passed, "explicitly binding the inaccessible private channel reports NO_ACCESS and keeps the interface unbound with only the accessible channel bindable");

            LOG.info("[interface-stale-probe] interface stale access smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[interface-stale-probe] interface stale access smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (be != null) {
                    for (int slot = 0; slot < BlackholeInterfaceBlockEntity.SLOT_COUNT; slot++) {
                        be.items.set(slot, ItemStack.EMPTY);
                    }
                }
                if (player != null) {
                    if (player.containerMenu instanceof BlackholeInterfaceMenu) {
                        player.doCloseContainer();
                    }
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                level.setBlock(pos, originalState, 3);
                data.channels.remove(channelPId);
                data.channels.remove(channelQId);
                data.drives.remove(drivePId);
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[interface-stale-probe] interface stale access smoke cleanup complete (restored={})",
                        level.getBlockState(pos).equals(originalState));
            } catch (Throwable cleanupFailure) {
                LOG.error("[interface-stale-probe] interface stale access smoke cleanup FAILED", cleanupFailure);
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

    private static StorageFeedback feedback(List<Object> packets) {
        StorageFeedbackPayload payload = last(packets, StorageFeedbackPayload.class);
        return payload == null ? null : StorageFeedback.fromOrdinal(payload.code());
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[interface-stale-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
