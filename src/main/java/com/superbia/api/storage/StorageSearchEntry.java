package com.superbia.api.storage;

/**
 * Immutable description of one stored item type as seen by the terminal search.
 *
 * @param itemId      registry id of the item, e.g. {@code minecraft:iron_ingot}
 * @param displayName current localized display name (plain text)
 * @param modId       namespace of the item, e.g. {@code minecraft}
 */
public record StorageSearchEntry(String itemId, String displayName, String modId) {
    public StorageSearchEntry {
        itemId = itemId == null ? "" : itemId;
        displayName = displayName == null ? "" : displayName;
        modId = modId == null ? "" : modId;
    }
}
