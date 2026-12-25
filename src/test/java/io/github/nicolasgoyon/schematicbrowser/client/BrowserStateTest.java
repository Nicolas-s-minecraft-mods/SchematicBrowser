package io.github.nicolasgoyon.schematicbrowser.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.schematicbrowser.download.DownloadError;
import io.github.nicolasgoyon.schematicbrowser.download.SchematicFormat;
import io.github.nicolasgoyon.schematicbrowser.litematica.PlacementResult;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicDetails;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import io.github.nicolasgoyon.schematicbrowser.source.SearchPage;
import io.github.nicolasgoyon.schematicbrowser.source.SearchQuery;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BrowserStateTest {
    private static final SchematicSummary HOUSE = new SchematicSummary(
            "test", "1", "House", "builder", Optional.empty(), List.of(), Optional.empty(), Optional.empty(),
            Optional.empty(), 3);

    private static final SchematicDetails DETAILS = new SchematicDetails(HOUSE, "A house", List.of(), Optional.empty(),
            Map.of(), Optional.empty(), URI.create("https://example.org/1.litematic"), SchematicFormat.LITEMATIC);

    private final BrowserState state = new BrowserState(true);

    private static SearchPage page(int number, int count, int items) {
        return new SearchPage(Collections.nCopies(items, HOUSE), number, count);
    }

    @Test
    void withNoSourceTheStateShowsAMessageAndNoPageButton() {
        BrowserState none = new BrowserState(false);
        assertEquals(BrowserState.NO_SOURCE, none.message().orElseThrow().key());
        assertFalse(none.hasNext());
        assertFalse(none.hasPrevious());
    }

    @Test
    void showsTheResultsOfTheLastSearchOnly() {
        int old = state.beginSearch(SearchQuery.of("a"));
        int last = state.beginSearch(SearchQuery.of("b"));
        state.searchDone(old, page(0, 1, 1));
        assertTrue(state.searching());
        assertTrue(state.page().items().isEmpty());
        state.searchDone(last, page(0, 3, 2));
        assertFalse(state.searching());
        assertEquals(2, state.page().items().size());
        assertTrue(state.hasNext());
        assertFalse(state.hasPrevious());
    }

    @Test
    void anEmptySearchShowsAMessage() {
        int ticket = state.beginSearch(SearchQuery.of("x"));
        state.searchDone(ticket, page(0, 0, 0));
        assertEquals(BrowserState.NO_RESULTS, state.message().orElseThrow().key());
        assertFalse(state.message().orElseThrow().error());
    }

    @Test
    void aFailedSearchShowsTheCause() {
        int ticket = state.beginSearch(SearchQuery.of("x"));
        state.searchFailed(ticket, SourceException.Cause.REFUSED);
        assertEquals(SourceException.Cause.REFUSED.translationKey(), state.message().orElseThrow().key());
        assertTrue(state.message().orElseThrow().error());
        assertFalse(state.searching());
    }

    @Test
    void showsTheDetailsOfTheLastSelectionOnly() {
        int old = state.select(HOUSE);
        int last = state.select(HOUSE);
        state.detailsDone(old, DETAILS);
        assertTrue(state.loadingDetails());
        assertFalse(state.canDownload());
        state.detailsDone(last, DETAILS);
        assertEquals(Optional.of(DETAILS), state.details());
        assertTrue(state.canDownload());
    }

    @Test
    void aNewSearchClearsTheSelection() {
        state.detailsDone(state.select(HOUSE), DETAILS);
        state.beginSearch(SearchQuery.of("b"));
        assertEquals(Optional.empty(), state.selected());
        assertFalse(state.canDownload());
    }

    @Test
    void aDownloadShowsItsProgressThenAllowsThePlacement() {
        state.detailsDone(state.select(HOUSE), DETAILS);
        state.beginDownload();
        assertFalse(state.canDownload());
        assertEquals(-1, state.progressPercent());
        state.progress(50, 200);
        assertEquals(25, state.progressPercent());
        assertFalse(state.canPlace());
        state.downloadDone(Path.of("schematics", "test", "House.litematic"));
        assertTrue(state.canPlace());
        assertTrue(state.canDownload());
        assertEquals(BrowserState.DOWNLOADED, state.message().orElseThrow().key());
        assertEquals(List.of("House.litematic"), state.message().orElseThrow().args());
    }

    @Test
    void anExistingFileAsksThePlayer() {
        state.detailsDone(state.select(HOUSE), DETAILS);
        state.beginDownload();
        state.downloadFailed(DownloadError.FILE_EXISTS);
        assertTrue(state.conflict());
        assertEquals(BrowserState.FILE_EXISTS_QUESTION, state.message().orElseThrow().key());
        state.beginDownload();
        assertFalse(state.conflict());
    }

    @Test
    void aFailedDownloadShowsTheCause() {
        state.detailsDone(state.select(HOUSE), DETAILS);
        state.beginDownload();
        state.downloadFailed(DownloadError.TOO_LARGE);
        assertFalse(state.conflict());
        assertFalse(state.canPlace());
        assertEquals(DownloadError.TOO_LARGE.translationKey(), state.message().orElseThrow().key());
        assertTrue(state.message().orElseThrow().error());
    }

    @Test
    void thePlacementShowsItsResultWithTheFileName() {
        state.detailsDone(state.select(HOUSE), DETAILS);
        state.beginDownload();
        state.downloadDone(Path.of("House.litematic"));
        state.placed(PlacementResult.MISSING);
        assertEquals(PlacementResult.MISSING.translationKey(), state.message().orElseThrow().key());
        assertEquals(List.of("House.litematic"), state.message().orElseThrow().args());
        assertFalse(state.message().orElseThrow().error());
        state.placed(PlacementResult.LOAD_FAILED);
        assertTrue(state.message().orElseThrow().error());
    }

    @Test
    void theSecondPageHasAPreviousPage() {
        int ticket = state.beginSearch(SearchQuery.of("a").withPage(1));
        state.searchDone(ticket, page(1, 2, 20));
        assertTrue(state.hasPrevious());
        assertFalse(state.hasNext());
    }

    @Test
    void aClickShowsTheNextPictureAndANewSelectionShowsTheFirst() {
        URI a = URI.create("https://example.org/a.png");
        URI b = URI.create("https://example.org/b.png");
        SchematicDetails details = new SchematicDetails(HOUSE, "", List.of(a, b), Optional.empty(), Map.of(),
                Optional.empty(), DETAILS.download(), DETAILS.format());
        assertEquals(List.of(), state.pictures());
        state.nextPicture();
        assertEquals(0, state.pictureIndex());
        state.detailsDone(state.select(HOUSE), details);
        assertEquals(List.of(a, b), state.pictures());
        state.nextPicture();
        assertEquals(1, state.pictureIndex());
        state.nextPicture();
        assertEquals(0, state.pictureIndex());
        state.nextPicture();
        state.detailsDone(state.select(HOUSE), details);
        assertEquals(0, state.pictureIndex());
    }

    @Test
    void detailsWithNoPictureUseThePictureOfTheList() {
        URI a = URI.create("https://example.org/a.png");
        SchematicSummary summary = new SchematicSummary(
                "test", "1", "House", "builder", Optional.of(a), List.of(), Optional.empty(), Optional.empty(),
                Optional.empty(), 3);
        state.detailsDone(state.select(summary), new SchematicDetails(summary, "", List.of(), Optional.empty(),
                Map.of(), Optional.empty(), DETAILS.download(), DETAILS.format()));
        assertEquals(List.of(a), state.pictures());
    }
}
