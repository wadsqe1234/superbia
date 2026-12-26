package com.superbia.api.storage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Client-side extension point for storage terminal search. Core search stays dependency-free; an
 * optional add-on may register a provider (for example a pinyin matcher). All registered providers
 * are OR-ed, so a failing or absent add-on never disables the built-in search.
 */
public final class StorageSearchApi {
    public static final int API_VERSION = 1;

    public record Registration(String id, int priority, StorageSearchProvider provider) {
        public Registration {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("search provider id must not be blank");
            }
            Objects.requireNonNull(provider, "provider");
        }
    }

    private static final CopyOnWriteArrayList<Registration> PROVIDERS = new CopyOnWriteArrayList<>();

    private StorageSearchApi() {}

    /**
     * Registers (or replaces, by id) a provider. Lower priority values are queried first; order is
     * irrelevant to the OR result and only matters for short-circuiting. Safe to call before screens
     * open; intended for client setup.
     */
    public static synchronized void register(String id, int priority, StorageSearchProvider provider) {
        Registration registration = new Registration(id, priority, provider);
        List<Registration> next = new ArrayList<>(PROVIDERS);
        next.removeIf(old -> old.id().equals(id));
        next.add(registration);
        next.sort(Comparator.comparingInt(Registration::priority).thenComparing(Registration::id));
        PROVIDERS.clear();
        PROVIDERS.addAll(next);
    }

    public static synchronized boolean unregister(String id) {
        return PROVIDERS.removeIf(old -> old.id().equals(id));
    }

    public static List<String> providerIds() {
        List<String> ids = new ArrayList<>();
        for (Registration registration : PROVIDERS) {
            ids.add(registration.id());
        }
        return List.copyOf(ids);
    }

    /** Core calls this per stored row; optional providers are isolated from the built-in search. */
    public static boolean matchesOptional(StorageSearchEntry entry, String normalizedQuery) {
        if (PROVIDERS.isEmpty()) {
            return false;
        }
        for (Registration registration : PROVIDERS) {
            try {
                if (registration.provider().matches(entry, normalizedQuery)) {
                    return true;
                }
            } catch (RuntimeException | LinkageError ignored) {
                // A broken optional provider must never break the built-in search.
            }
        }
        return false;
    }
}
