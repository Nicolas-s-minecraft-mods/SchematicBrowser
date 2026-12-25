package io.github.nicolasgoyon.schematicbrowser.picture;

import java.net.URI;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The pictures that the screen uses. The first request of a picture starts its loading.
 *
 * <p>When the cache is full, it releases the picture that the screen used last a long time ago. Use the cache on the
 * client thread only.
 *
 * @param <D> the data that a worker thread loads
 * @param <P> the picture that the client thread makes from the data
 */
public final class PictureCache<D, P> {
    /** The state of a picture. */
    public enum State { LOADING, READY, FAILED }

    /**
     * An entry of the cache.
     *
     * @param state the state of the picture
     * @param picture the picture, when the state is {@link State#READY}
     */
    public record Entry<P>(State state, Optional<P> picture) {
    }

    private final int capacity;
    private final Function<URI, CompletableFuture<D>> loader;
    private final Function<D, P> maker;
    private final Consumer<P> releaser;
    private final Executor clientThread;
    private final LinkedHashMap<URI, Entry<P>> entries = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * Makes an empty cache.
     *
     * @param capacity the maximum number of pictures
     * @param loader loads the data of a picture on a worker thread
     * @param maker makes the picture on the client thread
     * @param releaser releases the picture on the client thread
     * @param clientThread runs a task on the client thread
     */
    public PictureCache(int capacity, Function<URI, CompletableFuture<D>> loader, Function<D, P> maker,
            Consumer<P> releaser, Executor clientThread) {
        this.capacity = capacity;
        this.loader = loader;
        this.maker = maker;
        this.releaser = releaser;
        this.clientThread = clientThread;
    }

    /** Gives the entry of a picture. Starts the loading when the cache does not have the picture. */
    public Entry<P> get(URI uri) {
        Entry<P> entry = entries.get(uri);
        if (entry != null) {
            return entry;
        }
        Entry<P> loading = new Entry<>(State.LOADING, Optional.empty());
        entries.put(uri, loading);
        removeOldest();
        var _ = loader.apply(uri).whenCompleteAsync((data, error) -> loaded(uri, loading, data, error), clientThread);
        return loading;
    }

    private void loaded(URI uri, Entry<P> loading, D data, Throwable error) {
        // The cache removed the entry, or a new loading of the same picture started.
        if (entries.get(uri) != loading) {
            return;
        }
        entries.put(uri, error == null
                ? new Entry<>(State.READY, Optional.of(maker.apply(data)))
                : new Entry<>(State.FAILED, Optional.empty()));
    }

    private void removeOldest() {
        Iterator<Map.Entry<URI, Entry<P>>> oldest = entries.entrySet().iterator();
        while (entries.size() > capacity && oldest.hasNext()) {
            Entry<P> entry = oldest.next().getValue();
            oldest.remove();
            entry.picture().ifPresent(releaser);
        }
    }

    /** Removes the failures. The next request of these pictures starts a new loading. */
    public void forgetFailures() {
        entries.values().removeIf(entry -> entry.state() == State.FAILED);
    }
}
