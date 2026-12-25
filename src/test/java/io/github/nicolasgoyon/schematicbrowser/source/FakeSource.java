package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** A source with no network for the tests. It counts the requests. */
final class FakeSource implements SchematicSource {
    final AtomicInteger searches = new AtomicInteger();
    final AtomicInteger tagRequests = new AtomicInteger();
    final AtomicInteger detailRequests = new AtomicInteger();
    volatile boolean fail;

    @Override
    public String id() {
        return "fake";
    }

    @Override
    public String displayName() {
        return "Fake";
    }

    @Override
    public AllowedHosts allowedHosts() {
        return AllowedHosts.of(Set.of("example.org"));
    }

    @Override
    public List<Site> sites() {
        return List.of();
    }

    @Override
    public List<Tag> tags(Optional<String> siteId) throws SourceException {
        tagRequests.incrementAndGet();
        if (fail) {
            throw new SourceException(SourceException.Cause.NETWORK, "fail");
        }
        return List.of(new Tag("houses-" + siteId.orElse("all"), "Houses", Map.of()));
    }

    @Override
    public long minRequestIntervalMillis() {
        return 1000;
    }

    static SchematicSummary summary(String id) {
        return new SchematicSummary("fake", id, "Name " + id, "author", Optional.empty(), List.of(), Optional.empty(),
                Optional.empty(), Optional.empty(), 0);
    }

    @Override
    public SearchPage search(SearchQuery query) throws SourceException {
        searches.incrementAndGet();
        if (fail) {
            throw new SourceException(SourceException.Cause.REFUSED, "fail");
        }
        return new SearchPage(List.of(summary(query.text())), query.page(), 1);
    }

    @Override
    public SchematicDetails details(String schematicId) throws SourceException {
        detailRequests.incrementAndGet();
        if (fail) {
            throw new SourceException(SourceException.Cause.NOT_FOUND, "fail");
        }
        return new SchematicDetails(summary(schematicId), "", List.of(), Optional.empty(), Map.of(), Optional.empty(),
                URI.create("https://example.org/" + schematicId + ".litematic"), SchematicFormat.LITEMATIC);
    }
}
