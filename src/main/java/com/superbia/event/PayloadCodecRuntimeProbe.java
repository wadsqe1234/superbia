package com.superbia.event;

import com.superbia.AdvancedTotemFlashPayload;
import com.superbia.ChestFlightTogglePayload;
import com.superbia.DevFlags;
import com.superbia.FixedModeTogglePayload;
import com.superbia.Superbia;
import com.superbia.bomb.BombLaunchPayload;
import com.superbia.bomb.NukeDamageEndPayload;
import com.superbia.bomb.NukeDetonatePayload;
import com.superbia.bomb.NukeStrikePayload;
import com.superbia.bomb.OpenBombScreenPayload;
import com.superbia.guide.GuideSyncPayload;
import com.superbia.guide.OpenTerminalPayload;
import com.superbia.storage.net.BayBindChannelPayload;
import com.superbia.storage.net.BayCreateChannelPayload;
import com.superbia.storage.net.BayInfoPayload;
import com.superbia.storage.net.BayUnbindChannelPayload;
import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.DeltaEntry;
import com.superbia.storage.net.InterfaceBindChannelPayload;
import com.superbia.storage.net.InterfaceFilterAddNamePayload;
import com.superbia.storage.net.InterfaceFilterAddPayload;
import com.superbia.storage.net.InterfaceFilterRemovePayload;
import com.superbia.storage.net.InterfaceInfoPayload;
import com.superbia.storage.net.InterfaceSetAutoPickupPayload;
import com.superbia.storage.net.InterfaceSetFilterModePayload;
import com.superbia.storage.net.InterfaceSetModePayload;
import com.superbia.storage.net.InterfaceSetPickupRadiusPayload;
import com.superbia.storage.net.InterfaceUnbindPayload;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelListRequestPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeleteChannelPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageDepositPayload;
import com.superbia.storage.net.StorageExtractPayload;
import com.superbia.storage.net.StorageFeedbackPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageKeyOpenPayload;
import com.superbia.storage.net.StorageManageInfoRequestPayload;
import com.superbia.storage.net.StorageOpenRequestPayload;
import com.superbia.storage.net.StorageQuickDepositPayload;
import com.superbia.storage.net.StorageQuickWithdrawPayload;
import com.superbia.storage.net.StorageReaderStatePayload;
import com.superbia.storage.net.StorageReaderUnbindPayload;
import com.superbia.storage.net.StorageRenameChannelPayload;
import com.superbia.storage.net.StorageSetAccessModePayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageSubscribePayload;
import com.superbia.storage.net.StorageUnsubscribePayload;
import com.superbia.storage.net.StorageWhitelistAddPayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.StorageWhitelistRemovePayload;
import com.superbia.storage.net.TypeEntry;
import com.superbia.storage.net.WhitelistEntry;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Development-only read-only smoke probe that round-trips every migrated custom payload codec
 * through a registry-aware RegistryFriendlyByteBuf on a real dedicated server (including
 * ItemStack-bearing filters/icons/snapshot/delta entries, unicode and boundary values), asserting
 * full-frame consumption and value equality. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class PayloadCodecRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/codec-probe");
    private static final UUID ID = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    private PayloadCodecRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        RegistryAccess registries = event.getServer().overworld().registryAccess();
        int passed = 0;
        try {
            LOG.info("[codec-probe] payload codec smoke begin");
            boolean basic = rt(registries, StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MIN_VALUE))
                    & rt(registries, StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MAX_VALUE))
                    & rt(registries, StorageClosedPayload.CODEC, new StorageClosedPayload(ID, 7))
                    & rt(registries, StorageDeleteChannelPayload.CODEC, new StorageDeleteChannelPayload(ID))
                    & rt(registries, StorageManageInfoRequestPayload.CODEC, new StorageManageInfoRequestPayload(ID))
                    & rt(registries, StorageSubscribePayload.CODEC, new StorageSubscribePayload(ID))
                    & rt(registries, StorageUnsubscribePayload.CODEC, new StorageUnsubscribePayload(ID))
                    & rt(registries, StorageChannelListRequestPayload.CODEC, new StorageChannelListRequestPayload(42))
                    & rt(registries, BayUnbindChannelPayload.CODEC, new BayUnbindChannelPayload(Long.MIN_VALUE + 3))
                    & rt(registries, BayUnbindChannelPayload.CODEC, new BayUnbindChannelPayload(Long.MAX_VALUE - 3))
                    & rt(registries, InterfaceUnbindPayload.CODEC, new InterfaceUnbindPayload(Long.MAX_VALUE - 3))
                    & rt(registries, StorageOpenRequestPayload.CODEC, StorageOpenRequestPayload.INSTANCE)
                    & rt(registries, StorageReaderUnbindPayload.CODEC, new StorageReaderUnbindPayload())
                    & rt(registries, StorageKeyOpenPayload.CODEC, new StorageKeyOpenPayload());
            passed = check(basic, passed,
                    "scalar, boundary and unit storage payload codecs round-trip with zero leftover bytes");

            boolean actions = rt(registries, BayBindChannelPayload.CODEC, new BayBindChannelPayload(-123456789L, ID))
                    & rt(registries, BayCreateChannelPayload.CODEC, new BayCreateChannelPayload(987654321L, "星海仓库 alpha"))
                    & rt(registries, BayCreateChannelPayload.CODEC, new BayCreateChannelPayload(1L, ""))
                    & rt(registries, InterfaceBindChannelPayload.CODEC, new InterfaceBindChannelPayload(55L, ID))
                    & rt(registries, InterfaceFilterAddNamePayload.CODEC, new InterfaceFilterAddNamePayload(55L, "superbia:blackstone"))
                    & rt(registries, InterfaceFilterAddPayload.CODEC, new InterfaceFilterAddPayload(55L))
                    & rt(registries, InterfaceFilterRemovePayload.CODEC, new InterfaceFilterRemovePayload(55L, 7))
                    & rt(registries, InterfaceSetAutoPickupPayload.CODEC, new InterfaceSetAutoPickupPayload(55L, true))
                    & rt(registries, InterfaceSetFilterModePayload.CODEC, new InterfaceSetFilterModePayload(55L, 2))
                    & rt(registries, InterfaceSetModePayload.CODEC, new InterfaceSetModePayload(55L, 3))
                    & rt(registries, InterfaceSetPickupRadiusPayload.CODEC, new InterfaceSetPickupRadiusPayload(55L, 9))
                    & rt(registries, StorageDepositPayload.CODEC, new StorageDepositPayload(ID, true))
                    & rt(registries, StorageExtractPayload.CODEC, new StorageExtractPayload(ID, 4, 9999))
                    & rt(registries, StorageQuickDepositPayload.CODEC, new StorageQuickDepositPayload(ID, 35))
                    & rt(registries, StorageQuickWithdrawPayload.CODEC, new StorageQuickWithdrawPayload(ID, 12))
                    & rt(registries, StorageReaderStatePayload.CODEC, new StorageReaderStatePayload(ID, "已绑定频道"))
                    & rt(registries, StorageReaderStatePayload.CODEC, new StorageReaderStatePayload(null, null))
                    & rt(registries, StorageRenameChannelPayload.CODEC, new StorageRenameChannelPayload(ID, "renamed"))
                    & rt(registries, StorageSetAccessModePayload.CODEC, new StorageSetAccessModePayload(ID, true))
                    & rt(registries, StorageWhitelistAddPayload.CODEC, new StorageWhitelistAddPayload(ID, "Player_123"))
                    & rt(registries, StorageWhitelistRemovePayload.CODEC,
                            new StorageWhitelistRemovePayload(ID, UUID.fromString("fedcba98-7654-3210-fedc-ba9876543210")));
            passed = check(actions, passed,
                    "action and string records round-trip with unicode, boolean, int and uuid fields intact");

            ChannelSummary summary = new ChannelSummary(ID, "主仓库", OWNER, "Owner", true, true, false,
                    3, 4096, 8, 1234567890123L);
            ChannelSummary otherSummary = new ChannelSummary(ID, "公共仓库", OWNER, "好友", false, false, true,
                    0, 0, 0, 0L);
            WhitelistEntry whitelistEntry = new WhitelistEntry(OWNER, "好友");
            StorageHeaderPayload header = new StorageHeaderPayload(9, ID, "主仓库", OWNER, "Owner", true, true,
                    3, 4096, 8, 1234567890123L, 77L);
            BayInfoPayload bayInfo = new BayInfoPayload(123L, true, ID, "主仓库", "Owner", true, true,
                    3, 4096, 8, 1234567890123L, List.of(summary));
            boolean metadata = rt(registries, StorageChannelMetaPayload.CODEC,
                            new StorageChannelMetaPayload(ID, "主仓库", "Owner", true, 3, 4096))
                    & rt(registries, StorageHeaderPayload.CODEC, header)
                    & rt(registries, StorageChannelListPayload.CODEC, new StorageChannelListPayload(5, List.of(summary, otherSummary)))
                    & rt(registries, StorageChannelListPayload.CODEC, new StorageChannelListPayload(5, List.of()))
                    & rt(registries, StorageWhitelistPayload.CODEC, new StorageWhitelistPayload(ID, List.of(whitelistEntry)))
                    & rt(registries, BayInfoPayload.CODEC, bayInfo)
                    & rt(registries, BayInfoPayload.CODEC, new BayInfoPayload(1L, false, new UUID(0L, 0L), "", "", false,
                            false, 0, 0, 0, 0L, List.of()))
                    & rt(registries, StorageSnapshotCompletePayload.CODEC, new StorageSnapshotCompletePayload(9, 8, 77L))
                    & rt(registries, StorageDeltaPayload.CODEC,
                            new StorageDeltaPayload(9, 76L, 77L, List.of(new DeltaEntry(5, 0L, null))));
            passed = check(metadata, passed,
                    "metadata, channel summary/list, header, whitelist, bay info and completion payloads round-trip");

            ItemStack diamond = new ItemStack(Items.DIAMOND);
            ItemStack iron = new ItemStack(Items.IRON_INGOT);
            ItemStack log = new ItemStack(Items.OAK_LOG);
            log.set(DataComponents.CUSTOM_NAME, Component.literal("星海原木"));
            ItemStack stone = new ItemStack(Items.STONE);
            InterfaceInfoPayload fullInfo = new InterfaceInfoPayload(77L, true, false, ID, "主仓库", 1, 0,
                    true, 5, List.of(diamond, iron), List.of("item:minecraft:logs", "block:minecraft:stone"),
                    List.of(log, stone), List.of(summary), true);
            InterfaceInfoPayload emptyInfo = new InterfaceInfoPayload(77L, false, true, new UUID(0L, 0L), "", 0, 1,
                    false, 1, List.of(), List.of(), List.of(), List.of(), false);
            List<TypeEntry> types = List.of(new TypeEntry(1, 123L, diamond), new TypeEntry(2, 5L, log));
            StorageSnapshotChunkPayload chunk = new StorageSnapshotChunkPayload(9, 12, types);
            List<DeltaEntry> deltas = List.of(new DeltaEntry(1, 123L, diamond), new DeltaEntry(2, 0L, null),
                    new DeltaEntry(3, 8L, log));
            StorageDeltaPayload richDelta = new StorageDeltaPayload(9, 76L, 77L, deltas);
            StorageSnapshotChunkPayload emptyChunk = new StorageSnapshotChunkPayload(9, 0, List.of());
            InterfaceInfoPayload decodedInfo = roundTripValue(registries, InterfaceInfoPayload.CODEC, fullInfo);
            StorageSnapshotChunkPayload decodedChunk = roundTripValue(registries,
                    StorageSnapshotChunkPayload.CODEC, chunk);
            StorageDeltaPayload decodedDelta = roundTripValue(registries, StorageDeltaPayload.CODEC, richDelta);
            boolean itemPayloads = decodedInfo != null && sameInterfaceInfo(fullInfo, decodedInfo)
                    && decodedChunk != null && sameChunk(chunk, decodedChunk)
                    && decodedDelta != null && sameDelta(richDelta, decodedDelta)
                    & rt(registries, InterfaceInfoPayload.CODEC, emptyInfo)
                    & rt(registries, StorageSnapshotChunkPayload.CODEC, emptyChunk)
                    & rt(registries, BayInfoPayload.CODEC, bayInfo)
                    & rt(registries, StorageChannelListPayload.CODEC, new StorageChannelListPayload(3, List.of(summary)));
            passed = check(itemPayloads, passed,
                    "registry-aware payloads round-trip full filters, tag icons, bindable rows, snapshot rows and delta rows with ItemStacks");

            boolean bomb = rt(registries, BombLaunchPayload.CODEC, new BombLaunchPayload(30_000_000, -30_000_000, true))
                    & rt(registries, BombLaunchPayload.CODEC, new BombLaunchPayload(0, 0, false))
                    & rt(registries, OpenBombScreenPayload.CODEC, new OpenBombScreenPayload(true))
                    & rt(registries, OpenBombScreenPayload.CODEC, new OpenBombScreenPayload(false))
                    & rt(registries, NukeStrikePayload.CODEC, new NukeStrikePayload(Identifier.parse("minecraft:overworld"),
                            1.25D, -64.5D, 30000000.125D, 300))
                    & rt(registries, NukeDetonatePayload.CODEC, new NukeDetonatePayload(0.5D, 300.75D, -12.25D, Long.MIN_VALUE))
                    & rt(registries, NukeDetonatePayload.CODEC, new NukeDetonatePayload(-0.5D, 0.0D, 12.25D, Long.MAX_VALUE))
                    & rt(registries, NukeDamageEndPayload.CODEC, new NukeDamageEndPayload(0.5D, 200.0D, 0.5D));
            passed = check(bomb, passed,
                    "all five annihilation-bomb payload codecs round-trip bounds, identifiers, doubles and long seeds");

            String guideJson = "[{\"id\":\"superbia:test\",\"title\":\"星海 \\\"图鉴\\\"\"}]";
            boolean misc = rt(registries, AdvancedTotemFlashPayload.CODEC, AdvancedTotemFlashPayload.INSTANCE)
                    & rt(registries, ChestFlightTogglePayload.CODEC, new ChestFlightTogglePayload(true))
                    & rt(registries, ChestFlightTogglePayload.CODEC, new ChestFlightTogglePayload(false))
                    & rt(registries, FixedModeTogglePayload.CODEC, FixedModeTogglePayload.INSTANCE)
                    & rt(registries, GuideSyncPayload.CODEC, new GuideSyncPayload(guideJson))
                    & rt(registries, GuideSyncPayload.CODEC, new GuideSyncPayload("[]"))
                    & rt(registries, OpenTerminalPayload.CODEC, OpenTerminalPayload.INSTANCE);
            passed = check(misc, passed,
                    "totem, chest-flight, fixed-mode, guide-sync JSON and open-terminal payload codecs round-trip");

            LOG.info("[codec-probe] payload codec smoke PASS assertions={}", passed);
        } catch (Throwable failure) {
            LOG.error("[codec-probe] payload codec smoke FAIL after assertions={}", passed, failure);
        }
    }

    private static <T> boolean rt(RegistryAccess registries, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        T decoded = roundTripValue(registries, codec, value);
        if (decoded == null) {
            return false;
        }
        boolean equal = Objects.equals(decoded, value);
        if (!equal) {
            LOG.warn("[codec-probe] round-trip equality mismatch value={} decoded={}", value, decoded);
            return false;
        }
        return true;
    }

    private static <T> T roundTripValue(RegistryAccess registries, StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            codec.encode(buffer, value);
            int encodedBytes = buffer.readableBytes();
            T decoded = codec.decode(buffer);
            int remaining = buffer.readableBytes();
            if (remaining != 0) {
                LOG.warn("[codec-probe] round-trip leftover bytes value={} decoded={} encodedBytes={} remaining={}",
                        value, decoded, encodedBytes, remaining);
                return null;
            }
            return decoded;
        } catch (Throwable failure) {
            LOG.error("[codec-probe] round-trip threw for value={}", value, failure);
            return null;
        } finally {
            buffer.release();
        }
    }

    private static boolean sameStack(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return first == second;
        }
        return first.getCount() == second.getCount() && ItemStack.isSameItemSameComponents(first, second);
    }

    private static boolean sameStacks(List<ItemStack> first, List<ItemStack> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (!sameStack(first.get(i), second.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameInterfaceInfo(InterfaceInfoPayload first, InterfaceInfoPayload second) {
        return first.pos() == second.pos() && first.bound() == second.bound()
                && first.stale() == second.stale() && first.channelId().equals(second.channelId())
                && first.channelName().equals(second.channelName()) && first.mode() == second.mode()
                && first.filterMode() == second.filterMode() && first.autoPickup() == second.autoPickup()
                && first.pickupRadius() == second.pickupRadius()
                && sameStacks(first.filters(), second.filters())
                && first.tagFilters().equals(second.tagFilters())
                && sameStacks(first.tagIcons(), second.tagIcons())
                && first.bindable().equals(second.bindable())
                && first.canConfigure() == second.canConfigure();
    }

    private static boolean sameChunk(StorageSnapshotChunkPayload first, StorageSnapshotChunkPayload second) {
        if (first.subscriptionId() != second.subscriptionId() || first.sequence() != second.sequence()
                || first.entries().size() != second.entries().size()) {
            return false;
        }
        for (int i = 0; i < first.entries().size(); i++) {
            TypeEntry a = first.entries().get(i);
            TypeEntry b = second.entries().get(i);
            if (a.typeId() != b.typeId() || a.count() != b.count() || !sameStack(a.descriptor(), b.descriptor())) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameDelta(StorageDeltaPayload first, StorageDeltaPayload second) {
        if (first.subscriptionId() != second.subscriptionId() || first.baseRevision() != second.baseRevision()
                || first.revision() != second.revision() || first.deltas().size() != second.deltas().size()) {
            return false;
        }
        for (int i = 0; i < first.deltas().size(); i++) {
            DeltaEntry a = first.deltas().get(i);
            DeltaEntry b = second.deltas().get(i);
            if (a.typeId() != b.typeId() || a.newCount() != b.newCount() || !sameStack(a.descriptor(), b.descriptor())) {
                return false;
            }
        }
        return true;
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[codec-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
