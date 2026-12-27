package com.superbia.client.storage;

import com.superbia.storage.net.ChannelSummary;
import com.superbia.storage.net.StorageChannelListPayload;
import com.superbia.storage.net.StorageChannelMetaPayload;
import com.superbia.storage.net.StorageClosedPayload;
import com.superbia.storage.net.StorageDeltaPayload;
import com.superbia.storage.net.StorageHeaderPayload;
import com.superbia.storage.net.StorageSnapshotChunkPayload;
import com.superbia.storage.net.StorageSnapshotCompletePayload;
import com.superbia.storage.net.StorageWhitelistPayload;
import com.superbia.storage.net.WhitelistEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure JVM checks for the migrated terminal data model (no payload registration or UI). */
class StorageClientStateTest {
    private static final UUID CHANNEL = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OWNER = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    @Test
    void countFormattersKeepThresholdsAndSuffixes() {
        assertEquals("1,234,567", StorageClientState.formatCount(1_234_567L));
        assertEquals("99,999", StorageClientState.formatCompact(99_999L));
        assertEquals("100K", StorageClientState.formatCompact(100_000L));
        assertEquals("1.23M", StorageClientState.formatCompact(1_234_567L));
        assertEquals("999", StorageClientState.formatSlotCount(999L));
        assertEquals("1.5K", StorageClientState.formatSlotCount(1_500L));
        assertEquals("1M", StorageClientState.formatSlotCount(999_999L));
    }

    @Test
    void channelListAppliesOnlyMatchingRequestAndMetaUpdatesRows() {
        StorageClientState state = new StorageClientState();
        ChannelSummary summary = new ChannelSummary(CHANNEL, "atlas", OWNER, "Owner", false, true, true,
                2, 10, 3, 123L);
        state.lastRequestId = 7;
        state.onChannelList(new StorageChannelListPayload(6, List.of(summary)));
        assertEquals(0, state.channels.size());
        assertEquals(0, state.channelListRevision);

        state.onChannelList(new StorageChannelListPayload(7, List.of(summary)));
        assertEquals(1, state.channels.size());
        assertEquals(1, state.channelListRevision);

        state.onMeta(new StorageChannelMetaPayload(CHANNEL, "renamed", "NewOwner", true, 4, 20));
        ChannelSummary updated = state.channels.get(0);
        assertEquals("renamed", updated.name());
        assertEquals("NewOwner", updated.ownerName());
        assertTrue(updated.publicAccess());
        assertEquals(4, updated.installedDrives());
        assertEquals(20, updated.typeCapacity());
        assertEquals(123L, updated.totalCount(), "meta update must preserve live content totals");
    }

    @Test
    void snapshotRequiresContiguousSequenceAndMatchingCompletion() {
        StorageClientState state = new StorageClientState();
        state.resetForHeader(new StorageHeaderPayload(5, CHANNEL, "atlas", OWNER, "Owner",
                true, true, 1, 10, 0, 0L, 9L));
        assertEquals(StorageClientState.SyncPhase.SYNCING, state.phase);
        assertTrue(state.onChunk(new StorageSnapshotChunkPayload(5, 1, List.of())));
        assertEquals(StorageClientState.SyncPhase.WAITING_HEADER, state.phase);

        state.resetForHeader(new StorageHeaderPayload(6, CHANNEL, "atlas", OWNER, "Owner",
                true, true, 1, 10, 0, 0L, 9L));
        assertEquals(0, state.expectedChunkSeq);
        assertFalse(state.onChunk(new StorageSnapshotChunkPayload(6, 0, List.of())));
        assertEquals(1, state.expectedChunkSeq);
        assertTrue(state.onComplete(new StorageSnapshotCompletePayload(6, 0, 8L)));
        assertEquals(StorageClientState.SyncPhase.WAITING_HEADER, state.phase);

        state.resetForHeader(new StorageHeaderPayload(7, CHANNEL, "atlas", OWNER, "Owner",
                true, true, 1, 10, 0, 0L, 9L));
        assertFalse(state.onComplete(new StorageSnapshotCompletePayload(7, 0, 9L)));
        assertEquals(StorageClientState.SyncPhase.SYNCED, state.phase);
        assertTrue(state.isSynced());
        assertTrue(state.view().isEmpty());
    }

    @Test
    void deltaRevisionAndClosedChannelTransitionsAreIsolated() {
        StorageClientState state = new StorageClientState();
        state.resetForHeader(new StorageHeaderPayload(3, CHANNEL, "atlas", OWNER, "Owner",
                false, true, 1, 10, 0, 0L, 12L));
        assertFalse(state.onComplete(new StorageSnapshotCompletePayload(3, 0, 12L)));

        assertTrue(state.onDelta(new StorageDeltaPayload(3, 11L, 13L, List.of())));
        assertEquals(StorageClientState.SyncPhase.WAITING_HEADER, state.phase);
        assertEquals(12L, state.localRevision);

        state.resetForHeader(new StorageHeaderPayload(4, CHANNEL, "atlas", OWNER, "Owner",
                false, true, 1, 10, 0, 0L, 20L));
        assertFalse(state.onComplete(new StorageSnapshotCompletePayload(4, 0, 20L)));
        assertFalse(state.onDelta(new StorageDeltaPayload(4, 20L, 21L, List.of())));
        assertEquals(21L, state.localRevision);
        assertEquals(StorageClientState.SyncPhase.SYNCED, state.phase);
        assertFalse(state.onClosed(new StorageClosedPayload(UUID.randomUUID(), 1)));
        assertTrue(state.onClosed(new StorageClosedPayload(CHANNEL, 1)));
        assertNull(state.currentChannelId);
        assertEquals(StorageClientState.SyncPhase.IDLE, state.phase);
        assertNull(state.header);
    }

    @Test
    void whitelistsRouteToSubscribedAndListManageContexts() {
        StorageClientState state = new StorageClientState();
        state.resetForHeader(new StorageHeaderPayload(1, CHANNEL, "atlas", OWNER, "Owner",
                false, true, 1, 10, 0, 0L, 1L));
        WhitelistEntry member = new WhitelistEntry(OWNER, "Owner");
        state.onWhitelist(new StorageWhitelistPayload(CHANNEL, List.of(member)));
        assertEquals(List.of(member), state.whitelist);
        assertTrue(state.listManageWhitelist.isEmpty());

        ChannelSummary summary = new ChannelSummary(CHANNEL, "atlas", OWNER, "Owner", false, true, false,
                0, 3, 1, 42L);
        state.beginListManage(summary);
        assertEquals(CHANNEL, state.listManageChannelId);
        assertEquals(42L, state.listManageHeader.totalCount());
        state.onWhitelist(new StorageWhitelistPayload(CHANNEL, List.of(member)));
        assertEquals(List.of(member), state.listManageWhitelist);
        state.endListManage();
        assertNull(state.listManageChannelId);
        assertTrue(state.listManageWhitelist.isEmpty());
    }
}
