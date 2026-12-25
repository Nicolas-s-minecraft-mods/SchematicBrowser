package io.github.nicolasgoyon.schematicbrowser.source;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Sends the requests of one source off the render thread, with a cache and a request limit.
 *
 * <p>Each request runs on the executor. The client keeps a minimum time between two requests to the source. It keeps
 * the results for {@link #CACHE_TIME}. A failed request is not in the cache.
 */
public final class SourceClient {
    /** The time that the client keeps a result. */
    public static final Duration CACHE_TIME = Duration.ofMinutes(5);

    /** The maximum number of results in the cache. */
    public static final int CACHE_SIZE = 64;

    private final SchematicSource source;
    private final Executor executor;
    private final RequestGate gate;
    private final ResultCache<SearchQuery, SearchPage> searches;
    private final ResultCache<String, SchematicDetails> details;
    private final ResultCache<Optional<String>, List<Tag>> tags;

    public SourceClient(SchematicSource source, Executor executor) {
        this(source, executor, System::nanoTime, nanos -> TimeUnit.NANOSECONDS.sleep(nanos));
    }

    SourceClient(SchematicSource source, Executor executor, LongSupplier nanoClock, RequestGate.Sleeper sleeper) {
        this.source = source;
        this.executor = executor;
        this.gate = new RequestGate(
                TimeUnit.MILLISECONDS.toNanos(source.minRequestIntervalMillis()), nanoClock, sleeper);
        this.searches = new ResultCache<>(CACHE_SIZE, CACHE_TIME.toNanos(), nanoClock);
        this.details = new ResultCache<>(CACHE_SIZE, CACHE_TIME.toNanos(), nanoClock);
        this.tags = new ResultCache<>(CACHE_SIZE, CACHE_TIME.toNanos(), nanoClock);
    }

    /** Gives the source. */
    public SchematicSource source() {
        return source;
    }

    /**
     * Searches the schematics.
     *
     * @return the page. On a failure, the future fails with a {@link SourceException}.
     */
    public CompletableFuture<SearchPage> search(SearchQuery query) {
        return run(() -> {
            var cached = searches.get(query);
            if (cached.isPresent()) {
                return cached.get();
            }
            gate.await();
            SearchPage page = source.search(query);
            searches.put(query, page);
            return page;
        });
    }

    /**
     * Gives the details of one schematic.
     *
     * @return the details. On a failure, the future fails with a {@link SourceException}.
     */
    public CompletableFuture<SchematicDetails> details(String schematicId) {
        return run(() -> {
            var cached = details.get(schematicId);
            if (cached.isPresent()) {
                return cached.get();
            }
            gate.await();
            SchematicDetails result = source.details(schematicId);
            details.put(schematicId, result);
            return result;
        });
    }

    /**
     * Gives the tags of a site, or of all the sites.
     *
     * @return the tags. On a failure, the future fails with a {@link SourceException}.
     */
    public CompletableFuture<List<Tag>> tags(Optional<String> siteId) {
        return run(() -> {
            var cached = tags.get(siteId);
            if (cached.isPresent()) {
                return cached.get();
            }
            gate.await();
            List<Tag> result = source.tags(siteId);
            tags.put(siteId, result);
            return result;
        });
    }

    @FunctionalInterface
    private interface Request<T> {
        T call() throws SourceException, InterruptedException;
    }

    private <T> CompletableFuture<T> run(Request<T> request) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return request.call();
            } catch (SourceException e) {
                throw new CompletionException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CompletionException(new SourceException(SourceException.Cause.NETWORK, "Interrupted", e));
            }
        }, executor);
    }
}
