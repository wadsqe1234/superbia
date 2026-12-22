package com.superbia.storage.net;

import java.util.UUID;

/** One whitelisted player: UUID plus cached display name. */
public record WhitelistEntry(UUID id, String name) {
}
