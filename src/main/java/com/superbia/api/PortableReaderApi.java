package com.superbia.api;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry of add-on supplied portable-reader sources outside the player's main inventory.
 * The main inventory is always searched first; registered sources are queried in registration
 * order only when no main-inventory reader exists. No third-party mod is required to use or load
 * this API.
 */
public final class PortableReaderApi {
    public static final int API_VERSION = 1;

    private static final CopyOnWriteArrayList<PortableReaderSource> SOURCES = new CopyOnWriteArrayList<>();

    private PortableReaderApi() {}

    /** Registers a source. Null is rejected. Registering the same instance twice is a no-op. */
    public static synchronized void registerSource(PortableReaderSource source) {
        Objects.requireNonNull(source, "source");
        for (PortableReaderSource existing : SOURCES) {
            if (existing == source) {
                return;
            }
        }
        SOURCES.add(source);
    }

    /** Removes a previously registered source; returns whether it was registered. */
    public static synchronized boolean unregisterSource(PortableReaderSource source) {
        if (source == null) {
            return false;
        }
        for (int i = 0; i < SOURCES.size(); i++) {
            if (SOURCES.get(i) == source) {
                SOURCES.remove(i);
                return true;
            }
        }
        return false;
    }

    /** Immutable snapshot in registration order, for diagnostics and tests. */
    public static List<PortableReaderSource> sources() {
        return List.copyOf(SOURCES);
    }
}
