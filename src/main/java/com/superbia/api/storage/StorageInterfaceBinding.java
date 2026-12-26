package com.superbia.api.storage;

import java.util.Objects;
import java.util.UUID;

/**
 * Active storage-channel binding of a black hole interface.
 *
 * @param channelId the bound channel
 * @param actorId   the player whose channel access authorises this binding
 * @param revision  current content ledger revision of the bound channel, for cache invalidation
 */
public record StorageInterfaceBinding(UUID channelId, UUID actorId, long revision) {
    public StorageInterfaceBinding {
        Objects.requireNonNull(channelId, "channelId");
        Objects.requireNonNull(actorId, "actorId");
    }
}
