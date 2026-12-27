package com.superbia.event;

import com.mojang.authlib.GameProfile;
import com.superbia.DevFlags;
import com.superbia.ModDataComponents;
import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.block.ArtificialBlackholeDriveArrayBlock;
import com.superbia.block.BlackholeInterfaceBlock;
import com.superbia.block.BlackholeInterfaceBlockEntity;
import com.superbia.block.BlackholeReaderBlockEntity;
import com.superbia.block.DriveArrayBlockEntity;
import com.superbia.block.DriveArrayRegistrations;
import com.superbia.block.InterfaceRegistrations;
import com.superbia.block.ReaderRegistrations;
import com.superbia.guide.OpenTerminalPayload;
import com.superbia.menu.BlackholeInterfaceMenu;
import com.superbia.menu.DriveArrayMenu;
import com.superbia.menu.StorageTerminalMenu;
import com.superbia.storage.StorageManager;
import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.StorageFeedback;
import com.superbia.storage.data.ArrayDriveContents;
import com.superbia.storage.data.ChannelRecord;
import com.superbia.storage.data.SuperbiaStorageData;
import com.superbia.storage.data.TypeTable;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.StorageReaderStatePayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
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
 * Development-only integration-server smoke probe for the real server-side right-click entrypoints:
 * BlackholeInterfaceBlock.useWithoutItem/setPlacedBy, ArtificialBlackholeDriveArrayBlock.useWithoutItem/
 * setPlacedBy (including carried channel restore and transport component stripping),
 * BlackholeReaderBlock.useWithoutItem, PrideTerminalItem.use and PortableBlackholeReaderItem.use.
 * Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class BlockItemInteractionRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/block-item-probe");
    private BlockItemInteractionRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        StorageManager manager = StorageManager.get(server);
        SuperbiaStorageData data = manager.data();
        ListTag savedTypes = data.types.save();
        Map<UUID, String> savedNames = new LinkedHashMap<>(data.knownNames);
        UUID playerId = UUID.nameUUIDFromBytes("superbia-block-item-player".getBytes(StandardCharsets.UTF_8));
        BlockPos interfacePos = new BlockPos(452, 140, 466);
        BlockPos arrayPos = new BlockPos(454, 140, 466);
        BlockPos readerPos = new BlockPos(456, 140, 466);
        Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
        originals.put(interfacePos, level.getBlockState(interfacePos));
        originals.put(arrayPos, level.getBlockState(arrayPos));
        originals.put(readerPos, level.getBlockState(readerPos));
        UUID carriedChannelId = UUID.randomUUID();
        int passed = 0;
        ServerPlayer player = null;
        EmbeddedChannel embedded = null;
        DriveArrayBlockEntity arrayBe = null;
        try {
            LOG.info("[block-item-probe] block/item interaction smoke begin");
            ChannelRecord carriedChannel = data.createChannel(carriedChannelId, "carry-chan", playerId);
            carriedChannel.mode = AccessMode.PRIVATE;
            data.knownNames.put(playerId, "ProbeInteract");

            GameProfile profile = new GameProfile(playerId, "ProbeInteract");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(454.5D, 140.5D, 466.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));

            // ---------- BlackholeInterfaceBlock.useWithoutItem + setPlacedBy ----------
            level.setBlock(interfacePos, InterfaceRegistrations.BLOCK.get().defaultBlockState(), 3);
            BlackholeInterfaceBlockEntity iface = (BlackholeInterfaceBlockEntity) level.getBlockEntity(interfacePos);
            drain(embedded);
            InteractionResult ifaceUse = level.getBlockState(interfacePos).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(interfacePos), Direction.UP, interfacePos, false));
            List<Object> packets = drain(embedded);
            InterfaceInfoPayload ifaceInfo = last(packets, InterfaceInfoPayload.class);
            BlackholeInterfaceMenu ifaceMenu = player.containerMenu instanceof BlackholeInterfaceMenu m ? m : null;
            passed = check(ifaceUse == InteractionResult.CONSUME && ifaceMenu != null
                            && ifaceMenu.pos().equals(interfacePos) && ifaceMenu.be() == iface
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && ifaceInfo != null && ifaceInfo.pos() == interfacePos.asLong()
                            && !ifaceInfo.bound() && !ifaceInfo.stale()
                            && ifaceInfo.canConfigure() && ifaceInfo.bindable().size() == 1
                            && carriedChannelId.equals(ifaceInfo.bindable().get(0).id())
                            && "carry-chan".equals(ifaceInfo.bindable().get(0).name()),
                    passed, "interface block useWithoutItem returns CONSUME, opens its menu and sends InterfaceInfoPayload with the bindable channel");

            InterfaceRegistrations.BLOCK.get().setPlacedBy(level, interfacePos,
                    level.getBlockState(interfacePos), player, ItemStack.EMPTY);
            passed = check(playerId.equals(iface.owner),
                    passed, "interface setPlacedBy assigns ownership to the placing server player");

            // ---------- ArtificialBlackholeDriveArrayBlock.useWithoutItem ----------
            level.setBlock(arrayPos, DriveArrayRegistrations.BLOCK.get().defaultBlockState(), 3);
            if (!(level.getBlockEntity(arrayPos) instanceof DriveArrayBlockEntity placedArray)) {
                throw new AssertionError("array BE not created");
            }
            arrayBe = placedArray;
            drain(embedded);
            InteractionResult arrayUse = level.getBlockState(arrayPos).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(arrayPos), Direction.UP, arrayPos, false));
            packets = drain(embedded);
            BayInfoPayload bayInfo = last(packets, BayInfoPayload.class);
            DriveArrayMenu bayMenu = player.containerMenu instanceof DriveArrayMenu m ? m : null;
            passed = check(arrayUse == InteractionResult.CONSUME && bayMenu != null
                            && bayMenu.pos().equals(arrayPos) && bayMenu.be() == arrayBe
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && bayInfo != null && bayInfo.pos() == arrayPos.asLong()
                            && !bayInfo.bound() && bayInfo.channelId().equals(com.superbia.storage.StorageBayService.ZERO_UUID)
                            && bayInfo.bindable().size() == 1
                            && carriedChannelId.equals(bayInfo.bindable().get(0).id()),
                    passed, "drive array block useWithoutItem returns CONSUME, opens its menu and sends unbound BayInfoPayload with the bindable channel");

            arrayBe.placedChannel = carriedChannelId;
            ItemStack placedStack = new ItemStack(DriveArrayRegistrations.ITEM.get());
            placedStack.set(ModDataComponents.ARRAY_CHANNEL.get(), carriedChannelId);
            placedStack.set(ModDataComponents.ARRAY_CHANNEL_NAME.get(), "carry-chan");
            placedStack.set(ModDataComponents.ARRAY_DRIVES.get(), ArrayDriveContents.EMPTY);
            drain(embedded);
            DriveArrayRegistrations.BLOCK.get().setPlacedBy(level, arrayPos,
                    level.getBlockState(arrayPos), player, placedStack);
            packets = drain(embedded);
            bayInfo = last(packets, BayInfoPayload.class);
            passed = check(arrayBe.initialized && manager.loadedArrays().get(arrayBe.arrayId) == arrayBe
                            && !placedStack.has(ModDataComponents.ARRAY_CHANNEL.get())
                            && !placedStack.has(ModDataComponents.ARRAY_CHANNEL_NAME.get())
                            && !placedStack.has(ModDataComponents.ARRAY_DRIVES.get())
                            && carriedChannelId.equals(arrayBe.boundChannel)
                            && arrayBe.arrayId.equals(carriedChannel.boundArray)
                            && bayInfo != null && bayInfo.bound()
                            && carriedChannelId.equals(bayInfo.channelId())
                            && "carry-chan".equals(bayInfo.channelName())
                            && "ProbeInteract".equals(bayInfo.ownerName())
                            && bayInfo.owner() && !bayInfo.publicAccess()
                            && bayInfo.installedDrives() == 0 && bayInfo.typeCapacity() == 0
                            && bayInfo.bindable().isEmpty(),
                    passed, "array setPlacedBy initializes/registers the array, restores the carried channel binding, strips transport components and sends bound BayInfo");

            // ---------- BlackholeReaderBlock.useWithoutItem ----------
            level.setBlock(readerPos, ReaderRegistrations.BLOCK.get().defaultBlockState(), 3);
            BlackholeReaderBlockEntity reader = (BlackholeReaderBlockEntity) level.getBlockEntity(readerPos);
            drain(embedded);
            InteractionResult readerUse = level.getBlockState(readerPos).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(readerPos), Direction.UP, readerPos, false));
            packets = drain(embedded);
            StorageTerminalMenu readerMenu = player.containerMenu instanceof StorageTerminalMenu m ? m : null;
            passed = check(readerUse == InteractionResult.CONSUME && readerMenu != null
                            && readerPos.equals(readerMenu.readerPos)
                            && readerMenu.readerBindingPending && readerMenu.readerBoundChannel == null
                            && reader.boundChannel == null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "wall reader block useWithoutItem returns CONSUME and opens a pending reader menu for its position");

            // ---------- PrideTerminalItem.use ----------
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PRIDE_TERMINAL.get()));
            ItemStack terminalStack = player.getItemInHand(InteractionHand.MAIN_HAND);
            drain(embedded);
            InteractionResult terminalUse = terminalStack.getItem().use(level, player, InteractionHand.MAIN_HAND);
            packets = drain(embedded);
            passed = check(terminalUse == InteractionResult.CONSUME
                            && last(packets, OpenTerminalPayload.class) != null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) == null
                            && player.containerMenu == readerMenu,
                    passed, "Pride Terminal item use returns CONSUME and sends OpenTerminalPayload without opening a container menu");

            // ---------- PortableBlackholeReaderItem.use ----------
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(ReaderRegistrations.MOBILE_READER.get()));
            ItemStack mobileReader = player.getItemInHand(InteractionHand.MAIN_HAND);
            drain(embedded);
            InteractionResult mobileUse = mobileReader.getItem().use(level, player, InteractionHand.MAIN_HAND);
            packets = drain(embedded);
            StorageTerminalMenu mobileMenu = player.containerMenu instanceof StorageTerminalMenu m ? m : null;
            passed = check(mobileUse == InteractionResult.CONSUME && mobileMenu != null
                            && mobileMenu.readerHand == InteractionHand.MAIN_HAND
                            && mobileMenu.readerInventorySlot == -1
                            && mobileMenu.readerPos == null && mobileMenu.readerBindingPending
                            && mobileMenu.readerBoundChannel == null
                            && findPacket(packets, ClientboundOpenScreenPacket.class) != null
                            && last(packets, StorageReaderStatePayload.class) == null,
                    passed, "portable reader item use returns CONSUME and opens a pending main-hand reader menu via ReaderBindingService");

            LOG.info("[block-item-probe] block/item interaction smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[block-item-probe] block/item interaction smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                if (arrayBe != null) {
                    if (!arrayBe.broken) {
                        manager.onArrayBroken(arrayBe);
                    }
                    manager.loadedArrays().remove(arrayBe.arrayId, arrayBe);
                }
                data.channels.remove(carriedChannelId);
                if (player != null) {
                    if (player.containerMenu instanceof StorageTerminalMenu
                            || player.containerMenu instanceof BlackholeInterfaceMenu
                            || player.containerMenu instanceof DriveArrayMenu) {
                        player.doCloseContainer();
                    }
                    removePlayerListCache(server, playerId);
                }
                if (embedded != null) {
                    embedded.close();
                }
                for (Map.Entry<BlockPos, BlockState> entry : originals.entrySet()) {
                    level.setBlock(entry.getKey(), entry.getValue(), 3);
                }
                data.knownNames.clear();
                data.knownNames.putAll(savedNames);
                data.types = TypeTable.load(savedTypes);
                data.markDirty();
                LOG.info("[block-item-probe] block/item interaction smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[block-item-probe] block/item interaction smoke cleanup FAILED", cleanupFailure);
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

    private static <T> T findPacket(List<Object> packets, Class<T> type) {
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
        LOG.info("[block-item-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
