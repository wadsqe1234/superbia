package com.superbia.storage.core;

import java.util.Set;
import java.util.UUID;

/** Pure access-control and naming rules for storage channels. */
public final class StorageRules {
    private StorageRules() {}

    /**
     * Whether {@code actor} may read/write the channel contents.
     * The owner always has access; {@link AccessMode#PUBLIC} grants everyone access;
     * {@link AccessMode#PRIVATE} grants access to whitelisted players only.
     * The whitelist is ignored (but kept) while the channel is public.
     */
    public static boolean canAccess(AccessMode mode, UUID owner, Set<UUID> whitelist, UUID actor) {
        if (actor == null) {
            return false;
        }
        if (owner != null && owner.equals(actor)) {
            return true;
        }
        if (mode == AccessMode.PUBLIC) {
            return true;
        }
        return whitelist != null && whitelist.contains(actor);
    }

    /** Only the owner may manage a channel (rename, mode, whitelist, bind/unbind, delete). */
    public static boolean canManage(UUID owner, UUID actor) {
        return owner != null && owner.equals(actor);
    }

    /** Returns the trimmed channel name, or {@code null} when it is invalid. */
    public static String sanitizeChannelName(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.codePointCount(0, trimmed.length()) > StorageLimits.MAX_NAME_CHARS) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            if (Character.isISOControl(cp)) {
                return null;
            }
            i += Character.charCount(cp);
        }
        return trimmed;
    }

    /** Validates raw whitelist player-name input (trimmed length 1..32 code points, no control characters). */
    public static boolean isValidPlayerNameInput(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        int count = trimmed.codePointCount(0, trimmed.length());
        if (count < 1 || count > StorageLimits.MAX_PLAYER_NAME_CHARS) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            if (Character.isISOControl(cp)) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }
}
