package com.superbia.storage.data;

import com.superbia.storage.core.AccessMode;
import com.superbia.storage.core.ChannelLedger;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.UUID;

/**
 * Server-side world record of a storage channel: identity, metadata, access rules, array binding and
 * the aggregated {@link ChannelLedger}. Not a gameplay service; server main thread only.
 */
public final class ChannelRecord {
    public final UUID id;
    public String name;
    public final UUID owner;
    public AccessMode mode = AccessMode.PRIVATE;
    /** Always kept in insertion order; preserved (but ignored) while the channel is public. */
    public final LinkedHashSet<UUID> whitelist = new LinkedHashSet<>();
    /** Array currently bound to this channel, or {@code null}. */
    public UUID boundArray;
    public final ChannelLedger ledger;
    public long metaRevision;

    public ChannelRecord(UUID id, String name, UUID owner) {
        this(id, name, owner, new ChannelLedger(0L));
    }

    public ChannelRecord(UUID id, String name, UUID owner, ChannelLedger ledger) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
    }

    public boolean isPublic() {
        return this.mode.isPublic();
    }
}
