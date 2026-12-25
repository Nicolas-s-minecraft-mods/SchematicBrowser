package io.github.nicolasgoyon.schematicbrowser.source;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Puts more than one source in one list of results.
 *
 * <p>A page contains the page of each source, with one result of each source in turn. Thus a page can have more
 * results than the page size. With a site, only the source of this site gives results.
 *
 * <p>When a source fails, the page contains the results of the other sources. The search fails when each source fails.
 *
 * <p>The id of a schematic is {@code <source id>:<id in the source>}. The source id of a result stays the id of the
 * source that gives the result.
 */
public final class CombinedSource implements SchematicSource {
    private final List<SchematicSource> sources;

    /** Makes the combined source. The results of the first source are first. */
    public CombinedSource(List<SchematicSource> sources) {
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("No source");
        }
        this.sources = List.copyOf(sources);
    }

    @Override
    public String id() {
        return "all";
    }

    @Override
    public String displayName() {
        return sources.stream().map(SchematicSource::displayName).collect(Collectors.joining(", "));
    }

    @Override
    public AllowedHosts allowedHosts() {
        return AllowedHosts.of(sources.stream()
                .flatMap(source -> source.allowedHosts().hosts().stream())
                .collect(Collectors.toSet()));
    }

    @Override
    public List<Site> sites() {
        return sources.stream().flatMap(source -> source.sites().stream()).toList();
    }

    @Override
    public long minRequestIntervalMillis() {
        return sources.stream().mapToLong(SchematicSource::minRequestIntervalMillis).max().orElse(0);
    }

    /** Gives the sources for a site, or all the sources with no site. */
    private List<SchematicSource> sourcesOf(Optional<String> siteId) {
        return siteId.isEmpty() ? sources : sources.stream()
                .filter(source -> source.sites().stream().anyMatch(site -> site.id().equals(siteId.get())))
                .toList();
    }

    @FunctionalInterface
    private interface Request<T> {
        T send(SchematicSource source) throws SourceException;
    }

    /** Sends a request to each source of a site. Gives the answers of the sources that do not fail. */
    private <T> List<T> ask(Optional<String> siteId, Request<T> request) throws SourceException {
        List<T> answers = new ArrayList<>();
        SourceException failure = null;
        for (SchematicSource source : sourcesOf(siteId)) {
            try {
                answers.add(request.send(source));
            } catch (SourceException e) {
                failure = failure == null ? e : failure;
            }
        }
        if (answers.isEmpty() && failure != null) {
            throw failure;
        }
        return answers;
    }

    @Override
    public SearchPage search(SearchQuery query) throws SourceException {
        List<SearchPage> pages = ask(query.site(), source -> source.search(query));
        List<SchematicSummary> items = new ArrayList<>();
        int longest = pages.stream().mapToInt(page -> page.items().size()).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (SearchPage page : pages) {
                if (i < page.items().size()) {
                    items.add(withPrefix(page.items().get(i)));
                }
            }
        }
        boolean hasNext = pages.stream().anyMatch(page -> page.hasNext(query.pageSize()));
        return new SearchPage(items, query.page(), query.page() + (hasNext ? 2 : 1));
    }

    private static SchematicSummary withPrefix(SchematicSummary s) {
        return new SchematicSummary(s.sourceId(), s.sourceId() + ":" + s.id(), s.name(), s.author(), s.thumbnail(),
                s.tags(), s.site(), s.page(), s.gameVersion(), s.downloads());
    }

    /** {@inheritDoc} A tag that more than one source has is in the list one time. */
    @Override
    public List<Tag> tags(Optional<String> siteId) throws SourceException {
        List<Tag> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (List<Tag> tags : ask(siteId, source -> source.tags(siteId))) {
            tags.stream().filter(tag -> ids.add(tag.id())).forEach(result::add);
        }
        return result;
    }

    @Override
    public SchematicDetails details(String schematicId) throws SourceException {
        for (SchematicSource source : sources) {
            String prefix = source.id() + ":";
            if (schematicId.startsWith(prefix)) {
                SchematicDetails d = source.details(schematicId.substring(prefix.length()));
                return new SchematicDetails(withPrefix(d.summary()), d.description(), d.pictures(), d.size(),
                        d.materials(), d.license(), d.download(), d.format());
            }
        }
        throw new SourceException(SourceException.Cause.NOT_FOUND, "Bad schematic id: " + schematicId);
    }
}
