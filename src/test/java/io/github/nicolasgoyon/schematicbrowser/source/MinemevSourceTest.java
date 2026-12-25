package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests of the source MineMev with answers that were recorded from the API. No test uses the network. */
class MinemevSourceTest {
    private static final String API = "https://www.minemev.com/api/v2/";
    private static final String SUGAR_CANE = "minemev/058728bb-f4a0-4778-aa67-17adf35dca29";

    private final Map<URI, Answer> answers = new HashMap<>();
    private final List<URI> requests = new ArrayList<>();
    private final MinemevSource source = new MinemevSource((uri, timeout) -> {
        requests.add(uri);
        Answer answer = answers.get(uri);
        if (answer == null) {
            throw new IOException("No recorded answer for " + uri);
        }
        return new Transport.Response(answer.status(), OptionalLong.empty(), Optional.empty(),
                new ByteArrayInputStream(fixture(answer.fixture())));
    });

    private record Answer(int status, String fixture) {
    }

    private static byte[] fixture(String name) {
        try (InputStream in = MinemevSourceTest.class.getResourceAsStream("/fixtures/minemev/" + name)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void record(String uri, int status, String fixture) {
        answers.put(URI.create(uri), new Answer(status, fixture));
    }

    @Test
    void makesTheSearchUri() {
        SearchQuery query = new SearchQuery("iron farm", Optional.empty(), Optional.of("mob-farming"), Optional.of("1.21.1"),
                Sort.POPULAR, 2, 20);
        assertEquals(API + "search?page=3&pagesize=20&sort=downloads&search=iron%20farm&tag=mob-farming"
                + "&versions=1.21.1", MinemevSource.searchUri(query));
        assertEquals(API + "search?page=1&pagesize=20&sort=newest",
                MinemevSource.searchUri(new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NEWEST, 0,
                        20)));
    }

    @Test
    void aSearchInOneSiteUsesTheAddressOfTheSite() {
        SearchQuery query = new SearchQuery("", Optional.of("redenmc"), Optional.of("decorations"), Optional.empty(),
                Sort.NEWEST, 0, 20);
        assertEquals(API + "search/redenmc/?page=1&pagesize=20&sort=newest&tag=decorations",
                MinemevSource.searchUri(query));
    }

    @Test
    void theTagsOfAllTheSitesStartWithTheBuildingsAndHaveNoAlias() throws Exception {
        record(MinemevSource.TAG_TREE, 200, "tag-tree.json");
        List<Tag> tags = source.tags(Optional.empty());
        assertEquals("Bâtiments", tags.get(0).name("fr_fr"));
        List<String> ids = tags.stream().map(Tag::id).toList();
        assertTrue(ids.contains("storage-tech"));
        assertTrue(ids.contains("houses"));
        // The tag "redstone" is an alias in the recorded answer.
        assertFalse(ids.contains("redstone"));
        assertEquals("Maisons", tags.get(ids.indexOf("houses")).name("fr_fr"));
        assertEquals("Houses", tags.get(ids.indexOf("houses")).name("en_us"));
    }

    @Test
    void theTagsOfASiteComeFromItsPostsWithTheirParents() throws Exception {
        record(MinemevSource.TAG_TREE, 200, "tag-tree.json");
        record(API + "search/choculaterie/?page=1&pagesize=100&sort=downloads", 200, "choculaterie.json");
        List<Tag> tags = source.tags(Optional.of("choculaterie"));
        List<String> ids = tags.stream().map(Tag::id).toList();
        // No recorded post has the tag of the buildings. It is the parent of the houses.
        assertEquals(MinemevSource.BUILDINGS, tags.get(0));
        assertTrue(ids.contains("houses"));
        assertTrue(ids.contains("medieval-style"));
        assertFalse(ids.contains("falling-blocks"));
        assertEquals(ids.size(), Set.copyOf(ids).size());
        assertEquals(2, requests.size());
    }

    @Test
    void aBadTagTreeIsAFailure() {
        record(MinemevSource.TAG_TREE, 200, "not-found.json");
        assertEquals(SourceException.Cause.BAD_ANSWER,
                assertThrows(SourceException.class, () -> source.tags(Optional.empty())).reason());
    }

    @Test
    void thePageIsOnTheSiteOfThePostOrElseOnMineMev() throws Exception {
        String post = "LitematicaGen/91tv2026pjy5";
        record(API + "details/" + post + "/", 200, "details-litematicagen.json");
        record(API + "files/" + post + "/", 200, "files-redenmc.json");
        SchematicSummary reden = source.details(post).summary();
        assertEquals(Optional.of(URI.create("https://redenmc.com/litematica/91tv2026pjy5")), reden.page());
        assertEquals("RedenMC", reden.site().orElseThrow().name());
        assertEquals("Casseur de bedrock", reden.tags().get(0).name("fr_fr"));

        record(API + "details/" + SUGAR_CANE + "/", 200, "details.json");
        record(API + "files/" + SUGAR_CANE + "/", 200, "files-minemev.json");
        SchematicSummary minemev = source.details(SUGAR_CANE).summary();
        assertEquals(Optional.of(URI.create("https://www.minemev.com/p/" + SUGAR_CANE + "/")), minemev.page());
        assertEquals("MineMev", minemev.site().orElseThrow().name());
    }

    @Test
    void readsASearchPageWithThePostsOfAllTheSites() throws Exception {
        SearchQuery query = new SearchQuery("farm", Optional.empty(), Optional.empty(), Optional.empty(), Sort.NEWEST, 0, 3);
        record(MinemevSource.searchUri(query), 200, "search.json");
        SearchPage page = source.search(query);

        assertEquals(0, page.page());
        assertEquals(200, page.pageCount());
        assertTrue(page.hasNext(3));
        assertEquals(3, page.items().size());
        SchematicSummary first = page.items().get(0);
        assertEquals("minemev", first.sourceId());
        assertEquals(SUGAR_CANE, first.id());
        assertEquals("Sugar cane Farm", first.name());
        assertEquals("eser", first.author());
        assertEquals(11, first.downloads());
        assertEquals(List.of("sugar-cane"), first.tags().stream().map(Tag::id).toList());
        assertTrue(first.thumbnail().isPresent());
        assertEquals(List.of("minemev", "redenmc", "choculaterie"),
                page.items().stream().map(s -> s.id().substring(0, s.id().indexOf('/'))).toList());
    }

    @Test
    void encodesTheInvalidCharactersOfAPictureUri() throws Exception {
        SearchQuery query = new SearchQuery("", Optional.empty(), Optional.empty(), Optional.empty(), Sort.POPULAR, 1, 2);
        record(MinemevSource.searchUri(query), 200, "popular2.json");
        SearchPage page = source.search(query);

        SchematicSummary choculaterie = page.items().get(0);
        assertEquals("choculaterie", choculaterie.id().substring(0, choculaterie.id().indexOf('/')));
        URI thumbnail = choculaterie.thumbnail().orElseThrow();
        assertEquals("backend.choculaterie.com", thumbnail.getHost());
        assertTrue(thumbnail.getRawPath().endsWith("vorlagen%20bild%20schematic.png"), thumbnail.toString());
        assertEquals(Optional.of("26.3"), page.items().get(1).gameVersion());
    }

    @Test
    void readsTheDetailsAndTheFileOfASchematic() throws Exception {
        record(API + "details/" + SUGAR_CANE + "/", 200, "details.json");
        record(API + "files/" + SUGAR_CANE + "/", 200, "files-minemev.json");
        SchematicDetails details = source.details(SUGAR_CANE);

        assertEquals(SUGAR_CANE, details.summary().id());
        assertEquals("eser205", details.summary().author());
        assertEquals("Just build and afk", details.description());
        assertEquals(1, details.pictures().size());
        assertEquals(SchematicFormat.LITEMATIC, details.format());
        assertEquals(URI.create("https://www.minemev.com/api/minemev/download/058728bb-f4a0-4778-aa67-17adf35dca29"
                + "/Sugercane_Farm.litematic"), details.download());
        assertTrue(source.allowedHosts().allows(details.download()));
        assertTrue(details.size().isEmpty());
        assertTrue(details.license().isEmpty());
    }

    @Test
    void allowsTheFilesOfTheConnectedSites() throws Exception {
        String reden = "redenmc/4gt52k1071ksolotiters";
        record(API + "details/" + reden + "/", 200, "details.json");
        record(API + "files/" + reden + "/", 200, "files-redenmc.json");
        assertTrue(source.allowedHosts().allows(source.details(reden).download()));

        String mcodex = "MCodex/odzm9ylbr3blwbqwdgobzzys";
        record(API + "details/" + mcodex + "/", 200, "details.json");
        record(API + "files/" + mcodex + "/", 200, "files-mcodex.json");
        URI file = source.details(mcodex).download();
        assertEquals("cdn.mcodex.org", file.getHost());
        assertTrue(file.getRawPath().contains("%5Bbuild%5D%20guardian%20tech.litematic"), file.toString());
        assertTrue(source.allowedHosts().allows(file));
    }

    @Test
    void anUnknownPostIsNotFound() {
        String missing = "minemev/does-not-exist";
        record(API + "details/" + missing + "/", 404, "not-found.json");
        assertEquals(SourceException.Cause.NOT_FOUND,
                assertThrows(SourceException.class, () -> source.details(missing)).reason());
    }

    @Test
    void refusesABadIdWithNoRequest() {
        for (String id : List.of("", "minemev", "minemev/", "/abc", "../x", "minemev/..")) {
            assertEquals(SourceException.Cause.NOT_FOUND,
                    assertThrows(SourceException.class, () -> source.details(id)).reason(), id);
        }
        assertTrue(requests.isEmpty());
    }

    @Test
    void encodesTheIdInThePath() {
        assertEquals("a%2Fb%20c", MinemevSource.encode("a/b c"));
        assertFalse(MinemevSource.parseUri("http://www.minemev.com/a.png").isPresent());
        assertFalse(MinemevSource.parseUri("").isPresent());
    }

    @Test
    void theSourceHasASafeIdAndALimit() {
        assertEquals("minemev", source.id());
        assertTrue(source.minRequestIntervalMillis() >= 1000);
        assertFalse(source.allowedHosts().allows(URI.create("https://evil.example/x.litematic")));
    }
}
