package com.superbia.storage.net;

import java.util.UUID;

/** One row of the accessible-channel list (and of the bay "bindable channels" list). */
public record ChannelSummary(
        UUID id,
        String name,
        UUID ownerId,
        String ownerName,
        boolean publicAccess,
        boolean canManage,
        boolean bound,
        int installedDrives,
        int typeCapacity,
        int typeCount,
        long totalCount) {
}
