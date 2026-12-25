package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.download.FilePart;
import io.github.nicolasgoyon.schematicbrowser.download.PartFetcher;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import java.io.StringReader;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The source of Modrinth searches in the index of the mod. */
class ModrinthSourceTest {
    private static final String HASH = "0123456789abcdef".repeat(4);
    private static final String INDEX = """
            {"packs": [
            {"slug": "big", "title": "Big Pack", "author": "Ann", "license": "MIT", "downloads": 900,
             "date": "2024-01-01", "url": "https://cdn.modrinth.com/data/a/big.jar", "buildings": [
            ["Barn", "farms", 9, 8, 7, 100, 50, true, "a%s"],
            ["Oak house", "houses", 9, 8, 7, 200, 50, true, "b%s"],
            ["Stone house", "houses", 9, 8, 7, 300, 50, true, "c%s"]]},
            {"slug": "house-pack", "title": "House Pack", "author": "Bob", "license": "CC0-1.0", "downloads": 10,
             "date": "2025-01-01", "url": "https://cdn.modrinth.com/data/b/small.zip", "buildings": [
            ["Birch house", "houses", 5, 6, 7, 400, 60, false, "d%s"],
            ["Watchtower", "towers", 5, 6, 7, 500, 60, false, "e%s"]]}
            ]}
            """.replace("%s", HASH.substring(1));

    private final ModrinthSource source = new ModrinthSource(new StringReader(INDEX));

    private List<String> names(String text, Optional<String> tag, Sort sort) throws SourceException {
        return source.search(new SearchQuery(text, Optional.empty(), tag, Optional.empty(), sort, 0, 20))
                .items().stream().map(SchematicSummary::name).toList();
    }

    @Test
    void aSearchTakesOneBuildingOfEachPackInTurn() throws SourceException {
        // "Watchtower" is a result because of the title of its pack. The names with the text are first.
        assertEquals(List.of("Oak house", "Birch house", "Stone house", "Watchtower"),
                names("house", Optional.empty(), Sort.POPULAR));
        assertEquals(List.of("Birch house", "Oak house", "Stone house", "Watchtower"),
                names("House", Optional.empty(), Sort.NEWEST));
        assertEquals(List.of("Barn", "Birch house", "Oak house", "Stone house", "Watchtower"),
                names("", Optional.empty(), Sort.NAME));
    }

    @Test
    void aSearchReadsTheFrenchTagsAndEachWord() throws SourceException {
        assertEquals(List.of("Oak house", "Birch house", "Stone house"),
                names("maison", Optional.empty(), Sort.POPULAR));
        assertEquals(List.of("Oak house"), names("  house ann oak", Optional.empty(), Sort.POPULAR));
        assertEquals(List.of(), names("spaceship", Optional.empty(), Sort.POPULAR));
    }

    @Test
    void aTagFiltersTheResults() throws SourceException {
        assertEquals(List.of("Watchtower"), names("", Optional.of("towers"), Sort.POPULAR));
        assertEquals(5, names("", Optional.of("decorations"), Sort.POPULAR).size());
        assertEquals(List.of(), names("", Optional.of("pixel-art"), Sort.POPULAR));
    }

    @Test
    void theResultsHavePages() throws SourceException {
        SearchQuery query = new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NAME, 1, 2);
        SearchPage page = source.search(query);
        assertEquals(List.of("Oak house", "Stone house"),
                page.items().stream().map(SchematicSummary::name).toList());
        assertEquals(3, page.pageCount());
        assertEquals(List.of(), source.search(query.withPage(Integer.MAX_VALUE)).items());
    }

    @Test
    void theDetailsGiveTheFileThePageAndTheLicense() throws SourceException {
        SchematicDetails details = source.details("big/a" + HASH.substring(1, 12));
        assertEquals("Barn", details.summary().name());
        assertEquals(Optional.of(URI.create("https://modrinth.com/project/big")), details.summary().page());
        assertEquals(Optional.of(new SchematicDetails.Size(9, 8, 7)), details.size());
        assertEquals(Optional.of("MIT"), details.license());
        assertEquals("Pack: Big Pack", details.description());
        assertEquals(SchematicFormat.NBT, details.format());
        assertEquals(Optional.of(new FilePart(100, 50, true, "a" + HASH.substring(1))),
                FilePart.of(details.download()));
        assertThrows(SourceException.class, () -> source.details("big/unknown"));
    }

    @Test
    void aBadIndexGivesAFailure() {
        SearchQuery query = SearchQuery.of("house");
        for (String text : List.of("", "[]", "{")) {
            assertThrows(SourceException.class,
                    () -> new ModrinthSource(new StringReader(text)).search(query));
        }
    }

    @Test
    void eachBuildingOfTheModIsSafeToDownload() throws SourceException {
        ModrinthSource real = new ModrinthSource();
        Set<String> tags = new HashSet<>();
        Set<String> ids = new HashSet<>();
        SearchQuery query = new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NAME, 0,
                SearchQuery.MAX_PAGE_SIZE);
        int pageCount = real.search(query).pageCount();
        for (int page = 0; page < pageCount; page++) {
            for (SchematicSummary summary : real.search(query.withPage(page)).items()) {
                assertTrue(ids.add(summary.id()), summary.id());
                summary.tags().forEach(tag -> tags.add(tag.id()));
                URI uri = summary.thumbnail().orElseThrow();
                assertTrue(real.allowedHosts().allows(uri), uri.toString());
                assertTrue(FilePart.of(uri).orElseThrow().length() <= PartFetcher.MAX_BYTES, uri.toString());
            }
        }
        assertFalse(ids.isEmpty());
        assertEquals(real.tags(Optional.empty()).size(), tags.size());
    }
}
