package com.superbia.storage.core;

/**
 * Storage system numeric limits (pure Java, single source of truth).
 *
 * <p>All counts are {@code long}; {@code int} is only used for type ids, slot indexes and sizes.</p>
 */
public final class StorageLimits {
    private StorageLimits() {}

    /** Maximum distinct item types a single drive can hold. */
    public static final int TYPES_PER_DRIVE = 2048;
    /** Maximum number of drives installed in one array / channel. */
    public static final int MAX_DRIVES = 10;
    /** Maximum distinct item types a channel with all drives installed can hold. */
    public static final int MAX_TYPES_PER_CHANNEL = TYPES_PER_DRIVE * MAX_DRIVES;
    /** Maximum length of a channel name in code points. */
    public static final int MAX_NAME_CHARS = 32;
    /** Maximum UTF-8 byte length of a channel name on the wire. */
    public static final int MAX_NAME_BYTES = 128;
    /** Maximum length of a player name used for whitelist input. */
    public static final int MAX_PLAYER_NAME_CHARS = 32;
    /** Maximum whitelist entries per channel. */
    public static final int MAX_WHITELIST = 256;
    /** Maximum number of channel summaries in one channel list packet. */
    public static final int MAX_CHANNEL_LIST_ENTRIES = 1024;
    /** Maximum total item count in a ledger (per drive and per channel). */
    public static final long MAX_TOTAL_COUNT = Long.MAX_VALUE;
}
