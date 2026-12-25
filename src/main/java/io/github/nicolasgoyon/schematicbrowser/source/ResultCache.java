package io.github.nicolasgoyon.schematicbrowser.source;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * A small cache with a time limit for each value. When the cache is full, it removes the value that the mod used last
 * a long time ago. The class is safe for many threads.
 */
final class ResultCache<K, V> {
    private final int capacity;
    private final long ttlNanos;
    private final LongSupplier nanoClock;
    private final LinkedHashMap<K, Entry<V>> entries;

    private record Entry<V>(V value, long expiresAt) {
    }

    ResultCache(int capacity, long ttlNanos, LongSupplier nanoClock) {
        this.capacity = capacity;
        this.ttlNanos = ttlNanos;
        this.nanoClock = nanoClock;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(Map.Entry<K, Entry<V>> eldest) {
                return size() > ResultCache.this.capacity;
            }
        };
    }

    /** Gives the value of a key, when it exists and its time limit is not reached. */
    synchronized Optional<V> get(K key) {
        Entry<V> entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (nanoClock.getAsLong() - entry.expiresAt() >= 0) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    /** Keeps a value. */
    synchronized void put(K key, V value) {
        entries.put(key, new Entry<>(value, nanoClock.getAsLong() + ttlNanos));
    }

    /** Gives the number of values. */
    synchronized int size() {
        return entries.size();
    }
}
