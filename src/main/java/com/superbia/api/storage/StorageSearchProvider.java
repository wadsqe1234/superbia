package com.superbia.api.storage;

/**
 * Optional extra matcher for the storage terminal search bar. Providers are OR-ed with the built-in
 * localized-name / item-id substring match. Register on the client during client setup.
 */
@FunctionalInterface
public interface StorageSearchProvider {
    /**
     * @param entry           item being tested
     * @param normalizedQuery user query trimmed and lower-cased with {@link java.util.Locale#ROOT}
     * @return true when this provider considers the item a match
     */
    boolean matches(StorageSearchEntry entry, String normalizedQuery);
}
