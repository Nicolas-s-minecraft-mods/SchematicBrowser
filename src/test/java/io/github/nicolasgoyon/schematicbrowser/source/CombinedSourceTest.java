package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The combined source puts the results of all the sources in one list. */
class CombinedSourceTest {
    private static final String INDEX = """
            {"packs": [{"slug": "p", "title": "P", "author": "Ann", "license": "MIT", "downloads": 1,
             "date": "2024-01-01", "url": "https://cdn.modrinth.com/p.jar", "buildings": [
            ["House 1", "houses", 9, 8, 7, 1, 5, true, "1%1$s"],
            ["House 2", "houses", 9, 8, 7, 2, 5, true, "2%1$s"]]}]}
            """.formatted("0123456".repeat(9));

    private final FakeSource fake = new FakeSource();
    private final CombinedSource source =
            new CombinedSource(List.of(fake, new ModrinthSource(new StringReader(INDEX))));

    private static SearchQuery query(Optional<String> site, int pageSize) {
        return new SearchQuery("house", site, Optional.empty(), Optional.empty(), Sort.NAME, 0, pageSize);
    }

    private static List<String> names(SearchPage page) {
        return page.items().stream().map(SchematicSummary::name).toList();
    }

    @Test
    void aPageHasTheResultsOfEachSource() throws SourceException {
        SearchPage page = source.search(query(Optional.empty(), 1));
        assertEquals(List.of("Name house", "House 1"), names(page));
        assertTrue(page.hasNext(1));
        page = source.search(query(Optional.empty(), 20));
        assertEquals(List.of("Name house", "House 1", "House 2"), names(page));
        assertFalse(page.hasNext(20));
    }

    @Test
    void aSiteSelectsItsSource() throws SourceException {
        assertEquals(List.of("House 1", "House 2"), names(source.search(query(Optional.of("modrinth"), 20))));
        assertEquals(0, fake.searches.get());
        assertEquals(List.of("Modrinth"), source.sites().stream().map(Site::name).toList());
    }

    @Test
    void aFailedSourceDoesNotHideTheOtherSources() throws SourceException {
        fake.fail = true;
        assertEquals(List.of("House 1", "House 2"), names(source.search(query(Optional.empty(), 20))));
        assertTrue(source.tags(Optional.empty()).stream().anyMatch(tag -> tag.id().equals("houses")));
        CombinedSource one = new CombinedSource(List.of(fake));
        assertEquals(SourceException.Cause.REFUSED, assertThrows(SourceException.class,
                () -> one.search(query(Optional.empty(), 20))).reason());
    }

    @Test
    void theDetailsComeFromTheSourceOfTheResult() throws SourceException {
        for (SchematicSummary summary : source.search(query(Optional.empty(), 20)).items()) {
            SchematicDetails details = source.details(summary.id());
            assertEquals(summary.name().replace("Name ", ""), details.summary().name().replace("Name ", ""));
            assertEquals(summary.id(), details.summary().id());
            assertEquals(summary.sourceId(), details.summary().sourceId());
        }
        assertThrows(SourceException.class, () -> source.details("other:1"));
    }

    @Test
    void theHostsAndTheRequestLimitAreForAllTheSources() {
        assertEquals(Set.of("example.org", "modrinth.com"), source.allowedHosts().hosts());
        assertEquals(1000, source.minRequestIntervalMillis());
    }
}
