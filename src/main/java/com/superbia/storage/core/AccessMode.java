package com.superbia.storage.core;

import java.util.Locale;

/** Channel access mode. */
public enum AccessMode {
    PRIVATE,
    PUBLIC;

    public boolean isPublic() {
        return this == PUBLIC;
    }

    /** Lower-case name used in NBT ({@code "private"} / {@code "public"}). */
    public String serializedName() {
        return this == PUBLIC ? "public" : "private";
    }

    /** Tolerant ordinal lookup: unknown values fall back to {@link #PRIVATE}. */
    public static AccessMode fromOrdinal(int ordinal) {
        AccessMode[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return PRIVATE;
        }
        return values[ordinal];
    }

    /** Tolerant name lookup (case-insensitive): unknown values fall back to {@link #PRIVATE}. */
    public static AccessMode fromName(String name) {
        if (name == null) {
            return PRIVATE;
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        return "public".equals(normalized) ? PUBLIC : PRIVATE;
    }
}
