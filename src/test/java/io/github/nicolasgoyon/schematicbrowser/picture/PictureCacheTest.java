package io.github.nicolasgoyon.schematicbrowser.picture;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.nicolasgoyon.schematicbrowser.picture.PictureCache.State;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** The cache loads each picture one time and releases the pictures that it removes. */
class PictureCacheTest {
    private static final URI A = URI.create("https://example.org/a.png");
    private static final URI B = URI.create("https://example.org/b.png");
    private static final URI C = URI.create("https://example.org/c.png");

    private final List<URI> loads = new ArrayList<>();
    private final List<CompletableFuture<String>> futures = new ArrayList<>();
    private final List<String> released = new ArrayList<>();
    private final PictureCache<String, String> cache = new PictureCache<>(2, uri -> {
        loads.add(uri);
        CompletableFuture<String> future = new CompletableFuture<>();
        futures.add(future);
        return future;
    }, data -> "texture " + data, released::add, Runnable::run);

    @Test
    void loadsAPictureOneTime() {
        assertEquals(State.LOADING, cache.get(A).state());
        assertEquals(State.LOADING, cache.get(A).state());
        futures.get(0).complete("a");
        assertEquals(State.READY, cache.get(A).state());
        assertEquals(Optional.of("texture a"), cache.get(A).picture());
        assertEquals(List.of(A), loads);
    }

    @Test
    void releasesTheOldestPicture() {
        cache.get(A);
        futures.get(0).complete("a");
        cache.get(B);
        futures.get(1).complete("b");
        cache.get(A);
        cache.get(C);
        assertEquals(List.of("texture b"), released);
        assertEquals(State.READY, cache.get(A).state());
    }

    @Test
    void ignoresTheDataOfARemovedPicture() {
        cache.get(A);
        cache.get(B);
        cache.get(C);
        futures.get(0).complete("a");
        assertEquals(List.of(), released);
        assertEquals(State.LOADING, cache.get(A).state());
        assertEquals(List.of(A, B, C, A), loads);
    }

    @Test
    void triesAFailedPictureAgainOnlyAfterForgetFailures() {
        cache.get(A);
        futures.get(0).completeExceptionally(new IOException("no"));
        assertEquals(State.FAILED, cache.get(A).state());
        assertEquals(1, loads.size());
        cache.forgetFailures();
        assertEquals(State.LOADING, cache.get(A).state());
        assertEquals(2, loads.size());
    }
}
