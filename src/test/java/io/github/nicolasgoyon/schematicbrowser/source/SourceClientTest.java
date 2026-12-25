package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class SourceClientTest {
    private final FakeSource source = new FakeSource();
    private final AtomicLong clock = new AtomicLong(1_000_000_000L);
    private final List<Long> sleeps = new ArrayList<>();
    private final SourceClient client = new SourceClient(source, Runnable::run, clock::get, nanos -> {
        sleeps.add(nanos);
        clock.addAndGet(nanos);
    });

    @Test
    void searchesOnTheExecutor() throws Exception {
        List<Runnable> tasks = new ArrayList<>();
        SourceClient queued = new SourceClient(source, tasks::add);
        var future = queued.search(SearchQuery.of("house"));
        assertEquals(0, source.searches.get());
        assertEquals(1, tasks.size());
        tasks.get(0).run();
        assertEquals("Name house", future.get().items().get(0).name());
    }

    @Test
    void keepsTheResultsInTheCache() throws Exception {
        client.search(SearchQuery.of("house")).get();
        client.search(SearchQuery.of(" house ")).get();
        client.details("1").get();
        client.details("1").get();
        assertEquals(1, source.searches.get());
        assertEquals(1, source.detailRequests.get());
    }

    @Test
    void keepsTheTagsOfEachSiteInTheCache() throws Exception {
        assertEquals("houses-all", client.tags(Optional.empty()).get().get(0).id());
        assertEquals("houses-a", client.tags(Optional.of("a")).get().get(0).id());
        assertEquals("houses-a", client.tags(Optional.of("a")).get().get(0).id());
        assertEquals(2, source.tagRequests.get());
    }

    @Test
    void sendsTheRequestAgainAfterTheCacheTime() throws Exception {
        client.search(SearchQuery.of("house")).get();
        clock.addAndGet(SourceClient.CACHE_TIME.toNanos());
        client.search(SearchQuery.of("house")).get();
        assertEquals(2, source.searches.get());
    }

    @Test
    void waitsBetweenTwoRequests() throws Exception {
        client.search(SearchQuery.of("a")).get();
        clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(300));
        client.search(SearchQuery.of("b")).get();
        assertEquals(List.of(TimeUnit.MILLISECONDS.toNanos(700)), sleeps);
        client.details("c").get();
        assertEquals(List.of(TimeUnit.MILLISECONDS.toNanos(700), TimeUnit.MILLISECONDS.toNanos(1000)), sleeps);
    }

    @Test
    void doesNotWaitForAResultInTheCache() throws Exception {
        client.search(SearchQuery.of("a")).get();
        client.search(SearchQuery.of("a")).get();
        assertEquals(List.of(), sleeps);
    }

    @Test
    void doesNotKeepAFailure() throws Exception {
        source.fail = true;
        ExecutionException e = assertThrows(ExecutionException.class, () -> client.search(SearchQuery.of("a")).get());
        assertEquals(SourceException.Cause.REFUSED, assertInstanceOf(SourceException.class, e.getCause()).reason());
        source.fail = false;
        client.search(SearchQuery.of("a")).get();
        assertEquals(2, source.searches.get());
    }

    @Test
    void anotherPageIsAnotherRequest() throws Exception {
        SearchQuery query = SearchQuery.of("a");
        client.search(query).get();
        assertEquals(1, client.search(query.withPage(1)).get().page());
        assertEquals(2, source.searches.get());
    }
}
