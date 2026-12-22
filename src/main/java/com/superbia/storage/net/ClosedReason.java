package com.superbia.storage.net;

/** Reason carried by {@link StorageClosedPayload}; ordinals are wire values (append only). */
public enum ClosedReason {
    /** The channel was deleted by its owner. */
    DELETED,
    /** The viewer lost access (whitelist removal or switched back to private). */
    ACCESS_REVOKED,
    /** The viewer closed the menu (optional; usually no packet is sent). */
    MENU_CLOSED;

    /** Tolerant ordinal lookup; returns {@code null} for unknown wire values. */
    public static ClosedReason fromOrdinal(int ordinal) {
        ClosedReason[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }
}
