package com.superbia.storage.net;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** In-memory wire codec tests for scalar staged storage payloads; no client, server or payload registration. */
class StorageWireDtoRoundTripTest {
    private static final UUID ID = UUID.fromString("01234567-89ab-cdef-0123-456789abcdef");

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            codec.encode(buffer, value);
            T decoded = codec.decode(buffer);
            assertEquals(0, buffer.readableBytes(), "codec must consume its entire encoded frame");
            return decoded;
        } finally {
            buffer.release();
        }
    }

    @Test
    void primitiveAndUuidFramesRoundTripExactly() {
        assertEquals(new StorageFeedbackPayload(Integer.MIN_VALUE), roundTrip(StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MIN_VALUE)));
        assertEquals(new StorageFeedbackPayload(Integer.MAX_VALUE), roundTrip(StorageFeedbackPayload.CODEC, new StorageFeedbackPayload(Integer.MAX_VALUE)));
        assertEquals(new StorageClosedPayload(ID, 7), roundTrip(StorageClosedPayload.CODEC, new StorageClosedPayload(ID, 7)));
        assertEquals(new StorageDeleteChannelPayload(ID), roundTrip(StorageDeleteChannelPayload.CODEC, new StorageDeleteChannelPayload(ID)));
        assertEquals(new StorageManageInfoRequestPayload(ID), roundTrip(StorageManageInfoRequestPayload.CODEC, new StorageManageInfoRequestPayload(ID)));
        assertEquals(new StorageSubscribePayload(ID), roundTrip(StorageSubscribePayload.CODEC, new StorageSubscribePayload(ID)));
        assertEquals(new StorageUnsubscribePayload(ID), roundTrip(StorageUnsubscribePayload.CODEC, new StorageUnsubscribePayload(ID)));
        assertEquals(new StorageChannelListRequestPayload(42), roundTrip(StorageChannelListRequestPayload.CODEC, new StorageChannelListRequestPayload(42)));
        assertEquals(new BayUnbindChannelPayload(Long.MIN_VALUE + 3), roundTrip(BayUnbindChannelPayload.CODEC, new BayUnbindChannelPayload(Long.MIN_VALUE + 3)));
        assertEquals(new InterfaceUnbindPayload(Long.MAX_VALUE - 3), roundTrip(InterfaceUnbindPayload.CODEC, new InterfaceUnbindPayload(Long.MAX_VALUE - 3)));
    }

    @Test
    void unitPayloadsEncodeAsEmptyFramesAndRoundTrip() {
        assertEquals(new StorageOpenRequestPayload(), roundTrip(StorageOpenRequestPayload.CODEC, StorageOpenRequestPayload.INSTANCE));
        assertEquals(new StorageReaderUnbindPayload(), roundTrip(StorageReaderUnbindPayload.CODEC, new StorageReaderUnbindPayload()));
        assertEquals(new StorageKeyOpenPayload(), roundTrip(StorageKeyOpenPayload.CODEC, new StorageKeyOpenPayload()));
    }

    @Test
    void actionAndStringRecordsRoundTripExactly() {
        assertEquals(new BayBindChannelPayload(-123456789L, ID), roundTrip(BayBindChannelPayload.CODEC, new BayBindChannelPayload(-123456789L, ID)));
        assertEquals(new BayCreateChannelPayload(987654321L, "星海仓库 alpha"), roundTrip(BayCreateChannelPayload.CODEC, new BayCreateChannelPayload(987654321L, "星海仓库 alpha")));
        assertEquals(new BayCreateChannelPayload(1L, ""), roundTrip(BayCreateChannelPayload.CODEC, new BayCreateChannelPayload(1L, "")));
        assertEquals(new InterfaceBindChannelPayload(55L, ID), roundTrip(InterfaceBindChannelPayload.CODEC, new InterfaceBindChannelPayload(55L, ID)));
        assertEquals(new InterfaceFilterAddNamePayload(55L, "superbia:blackstone"), roundTrip(InterfaceFilterAddNamePayload.CODEC, new InterfaceFilterAddNamePayload(55L, "superbia:blackstone")));
        assertEquals(new InterfaceFilterAddPayload(55L), roundTrip(InterfaceFilterAddPayload.CODEC, new InterfaceFilterAddPayload(55L)));
        assertEquals(new InterfaceFilterRemovePayload(55L, 7), roundTrip(InterfaceFilterRemovePayload.CODEC, new InterfaceFilterRemovePayload(55L, 7)));
        assertEquals(new InterfaceSetAutoPickupPayload(55L, true), roundTrip(InterfaceSetAutoPickupPayload.CODEC, new InterfaceSetAutoPickupPayload(55L, true)));
        assertEquals(new InterfaceSetFilterModePayload(55L, 2), roundTrip(InterfaceSetFilterModePayload.CODEC, new InterfaceSetFilterModePayload(55L, 2)));
        assertEquals(new InterfaceSetModePayload(55L, 3), roundTrip(InterfaceSetModePayload.CODEC, new InterfaceSetModePayload(55L, 3)));
        assertEquals(new InterfaceSetPickupRadiusPayload(55L, 9), roundTrip(InterfaceSetPickupRadiusPayload.CODEC, new InterfaceSetPickupRadiusPayload(55L, 9)));
        assertEquals(new StorageDepositPayload(ID, true), roundTrip(StorageDepositPayload.CODEC, new StorageDepositPayload(ID, true)));
        assertEquals(new StorageExtractPayload(ID, 4, 9999), roundTrip(StorageExtractPayload.CODEC, new StorageExtractPayload(ID, 4, 9999)));
        assertEquals(new StorageQuickDepositPayload(ID, 35), roundTrip(StorageQuickDepositPayload.CODEC, new StorageQuickDepositPayload(ID, 35)));
        assertEquals(new StorageQuickWithdrawPayload(ID, 12), roundTrip(StorageQuickWithdrawPayload.CODEC, new StorageQuickWithdrawPayload(ID, 12)));
        assertEquals(new StorageReaderStatePayload(ID, "已绑定频道"), roundTrip(StorageReaderStatePayload.CODEC, new StorageReaderStatePayload(ID, "已绑定频道")));
        assertEquals(new StorageReaderStatePayload(null, null), roundTrip(StorageReaderStatePayload.CODEC, new StorageReaderStatePayload(null, null)));
        assertEquals(new StorageRenameChannelPayload(ID, "renamed"), roundTrip(StorageRenameChannelPayload.CODEC, new StorageRenameChannelPayload(ID, "renamed")));
        assertEquals(new StorageSetAccessModePayload(ID, true), roundTrip(StorageSetAccessModePayload.CODEC, new StorageSetAccessModePayload(ID, true)));
        assertEquals(new StorageWhitelistAddPayload(ID, "Player_123"), roundTrip(StorageWhitelistAddPayload.CODEC, new StorageWhitelistAddPayload(ID, "Player_123")));
        UUID removed = UUID.fromString("fedcba98-7654-3210-fedc-ba9876543210");
        assertEquals(new StorageWhitelistRemovePayload(ID, removed), roundTrip(StorageWhitelistRemovePayload.CODEC, new StorageWhitelistRemovePayload(ID, removed)));
    }

    @Test
    void metadataHeadersAndPureEntryListsRoundTrip() {
        UUID owner = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        var summary = new ChannelSummary(ID, "主仓库", owner, "Owner", true, true, false, 3, 4096, 8, 1234567890123L);
        var whitelist = new WhitelistEntry(owner, "好友");
        assertEquals(new StorageChannelMetaPayload(ID, "主仓库", "Owner", true, 3, 4096),
                roundTrip(StorageChannelMetaPayload.CODEC, new StorageChannelMetaPayload(ID, "主仓库", "Owner", true, 3, 4096)));
        assertEquals(new StorageHeaderPayload(9, ID, "主仓库", owner, "Owner", true, true, 3, 4096, 8, 1234567890123L, 77L),
                roundTrip(StorageHeaderPayload.CODEC, new StorageHeaderPayload(9, ID, "主仓库", owner, "Owner", true, true, 3, 4096, 8, 1234567890123L, 77L)));
        assertEquals(new StorageChannelListPayload(5, List.of(summary)),
                roundTrip(StorageChannelListPayload.CODEC, new StorageChannelListPayload(5, List.of(summary))));
        assertEquals(new StorageChannelListPayload(5, List.of()),
                roundTrip(StorageChannelListPayload.CODEC, new StorageChannelListPayload(5, List.of())));
        assertEquals(new StorageWhitelistPayload(ID, List.of(whitelist)),
                roundTrip(StorageWhitelistPayload.CODEC, new StorageWhitelistPayload(ID, List.of(whitelist))));
        assertEquals(new BayInfoPayload(123L, true, ID, "主仓库", "Owner", true, true, 3, 4096, 8, 1234567890123L, List.of(summary)),
                roundTrip(BayInfoPayload.CODEC, new BayInfoPayload(123L, true, ID, "主仓库", "Owner", true, true, 3, 4096, 8, 1234567890123L, List.of(summary))));
        assertEquals(new StorageSnapshotCompletePayload(9, 8, 77L),
                roundTrip(StorageSnapshotCompletePayload.CODEC, new StorageSnapshotCompletePayload(9, 8, 77L)));
        assertEquals(new StorageDeltaPayload(9, 76L, 77L, List.of(new DeltaEntry(5, 0L, null))),
                roundTrip(StorageDeltaPayload.CODEC, new StorageDeltaPayload(9, 76L, 77L, List.of(new DeltaEntry(5, 0L, null)))));
    }

    @Test
    void emptyDescriptorCollectionsRoundTripWithoutTouchingItemRegistry() {
        var info = new InterfaceInfoPayload(77L, true, false, ID, "主仓库", 1, 0, true, 5,
                List.of(), List.of(), List.of(), List.of(), true);
        assertEquals(info, roundTrip(InterfaceInfoPayload.CODEC, info));
        var emptyChunk = new StorageSnapshotChunkPayload(9, 0, List.of());
        assertEquals(emptyChunk, roundTrip(StorageSnapshotChunkPayload.CODEC, emptyChunk));
    }
}
