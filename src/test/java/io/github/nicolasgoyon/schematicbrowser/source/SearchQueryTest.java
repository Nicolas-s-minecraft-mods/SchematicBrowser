package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SearchQueryTest {
    @Test
    void removesTheSpacesAroundTheText() {
        assertEquals("oak house", SearchQuery.of("  oak house ").text());
    }

    @Test
    void refusesBadPages() {
        assertThrows(IllegalArgumentException.class,
                () -> new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NAME, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NAME, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new SearchQuery(
                "", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NAME, 0, SearchQuery.MAX_PAGE_SIZE + 1));
    }

    @Test
    void tellsIfANextPageExists() {
        List<SchematicSummary> two = List.of(FakeSource.summary("1"), FakeSource.summary("2"));
        assertTrue(new SearchPage(two, 0, 2).hasNext(2));
        assertFalse(new SearchPage(two, 1, 2).hasNext(2));
        assertTrue(new SearchPage(two, 5, -1).hasNext(2));
        assertFalse(new SearchPage(two, 5, -1).hasNext(3));
    }
}
