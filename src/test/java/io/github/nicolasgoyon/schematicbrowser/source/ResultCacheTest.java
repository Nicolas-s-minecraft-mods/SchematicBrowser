package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ResultCacheTest {
    private final AtomicLong clock = new AtomicLong();
    private final ResultCache<String, Integer> cache = new ResultCache<>(2, 100, clock::get);

    @Test
    void removesTheValueThatTheModUsedLastALongTimeAgo() {
        cache.put("a", 1);
        cache.put("b", 2);
        cache.get("a");
        cache.put("c", 3);
        assertEquals(Optional.of(1), cache.get("a"));
        assertEquals(Optional.empty(), cache.get("b"));
        assertEquals(Optional.of(3), cache.get("c"));
        assertEquals(2, cache.size());
    }

    @Test
    void removesAValueAfterItsTime() {
        cache.put("a", 1);
        clock.set(99);
        assertEquals(Optional.of(1), cache.get("a"));
        clock.set(100);
        assertEquals(Optional.empty(), cache.get("a"));
        assertEquals(0, cache.size());
    }
}
