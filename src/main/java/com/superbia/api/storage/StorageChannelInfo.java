package com.superbia.api.storage;

import java.util.UUID;

/** Stable read-only summary of a storage channel. */
public record StorageChannelInfo(
        UUID id,
        String name,
        UUID ownerId,
        boolean publicAccess,
        int installedDrives,
        int typeCapacity,
        int typeCount,
        long totalCount) {
}
