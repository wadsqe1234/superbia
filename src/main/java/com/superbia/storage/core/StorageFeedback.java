package com.superbia.storage.core;

import java.util.Locale;

/**
 * Result / feedback codes shared by server logic and the network layer.
 *
 * <p>The ordinal is written on the wire: only append new constants, never reorder.
 * The client language key is {@code gui.superbia.storage.msg.<lower-case name>}.</p>
 */
public enum StorageFeedback {
    OK,
    INVALID_REQUEST,
    NO_ACCESS,
    NOT_OWNER,
    CHANNEL_NOT_FOUND,
    CHANNEL_EXISTS,
    NAME_INVALID,
    ALREADY_BOUND,
    NOT_BOUND,
    CHANNEL_IN_USE,
    NOT_STORABLE,
    NOTHING_HELD,
    TYPES_FULL,
    CHANNEL_FULL,
    CURSOR_BLOCKED,
    PLAYER_NOT_FOUND,
    CANNOT_ADD_SELF,
    ALREADY_WHITELISTED,
    WHITELIST_FULL,
    LOOKUP_PENDING,
    CAPACITY_OVERFLOW,
    DRIVE_INVALID,
    DRIVE_DUPLICATE,
    DRIVE_OCCUPIED,
    ARRAY_BUSY,
    INTERNAL_ERROR,
    INVENTORY_FULL,
    ITEM_NOT_FOUND;

    /** Tolerant ordinal lookup for untrusted network input; unknown values map to {@link #INVALID_REQUEST}. */
    public static StorageFeedback fromOrdinal(int ordinal) {
        StorageFeedback[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return INVALID_REQUEST;
        }
        return values[ordinal];
    }

    public String langKey() {
        return "gui.superbia.storage.msg." + name().toLowerCase(Locale.ROOT);
    }
}
