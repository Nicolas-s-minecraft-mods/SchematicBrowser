package io.github.nicolasgoyon.schematicbrowser.client;

import io.github.nicolasgoyon.schematicbrowser.download.DownloadError;
import io.github.nicolasgoyon.schematicbrowser.litematica.PlacementResult;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicDetails;
import io.github.nicolasgoyon.schematicbrowser.source.SchematicSummary;
import io.github.nicolasgoyon.schematicbrowser.source.SearchPage;
import io.github.nicolasgoyon.schematicbrowser.source.SearchQuery;
import io.github.nicolasgoyon.schematicbrowser.source.SourceException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The state of the browser screen, with no Minecraft class. The screen shows this state.
 *
 * <p>Use the state on the client thread only. Each request gets a ticket. A result with an old ticket has no effect:
 * the player started a newer request.
 */
public final class BrowserState {
    /** The key of the message when no source is enabled. */
    public static final String NO_SOURCE = "schematicbrowser.screen.no_source";

    /** The key of the message when a search finds nothing. */
    public static final String NO_RESULTS = "schematicbrowser.screen.no_results";

    /** The key of the message after a download. Argument: the file name. */
    public static final String DOWNLOADED = "schematicbrowser.download.done";

    /** The key of the question when the file exists. Argument: the file name. */
    public static final String FILE_EXISTS_QUESTION = "schematicbrowser.download.exists";

    /**
     * A message for the player.
     *
     * @param key the translation key
     * @param args the arguments of the text
     * @param error true for an error
     */
    public record Message(String key, List<String> args, boolean error) {
        public Message {
            args = List.copyOf(args);
        }
    }

    private final boolean hasSource;
    private SearchQuery query = SearchQuery.of("");
    private SearchPage page = new SearchPage(List.of(), 0, 0);
    private boolean searching;
    private int searchTicket;
    private Optional<SchematicSummary> selected = Optional.empty();
    private Optional<SchematicDetails> details = Optional.empty();
    private int picture;
    private boolean loadingDetails;
    private int detailsTicket;
    private boolean downloading;
    private long done;
    private long total = -1;
    private Optional<Path> downloaded = Optional.empty();
    private boolean conflict;
    private Optional<Message> message = Optional.empty();

    /** Makes the state. With no enabled source, the state shows a message and allows no request. */
    public BrowserState(boolean hasSource) {
        this.hasSource = hasSource;
        if (!hasSource) {
            message = Optional.of(new Message(NO_SOURCE, List.of(), false));
        }
    }

    /** Starts a search. Gives the ticket of the request. */
    public int beginSearch(SearchQuery newQuery) {
        query = newQuery;
        searching = true;
        selected = Optional.empty();
        details = Optional.empty();
        loadingDetails = false;
        detailsTicket++;
        downloaded = Optional.empty();
        conflict = false;
        message = Optional.empty();
        return ++searchTicket;
    }

    /** Shows the results of a search. */
    public void searchDone(int ticket, SearchPage result) {
        if (ticket != searchTicket) {
            return;
        }
        searching = false;
        page = result;
        if (result.items().isEmpty()) {
            message = Optional.of(new Message(NO_RESULTS, List.of(), false));
        }
    }

    /** Shows the failure of a search. */
    public void searchFailed(int ticket, SourceException.Cause cause) {
        if (ticket != searchTicket) {
            return;
        }
        searching = false;
        page = new SearchPage(List.of(), query.page(), 0);
        message = Optional.of(new Message(cause.translationKey(), List.of(), true));
    }

    /** Selects a schematic. Gives the ticket of the request of its details. */
    public int select(SchematicSummary summary) {
        selected = Optional.of(summary);
        details = Optional.empty();
        loadingDetails = true;
        downloaded = Optional.empty();
        conflict = false;
        message = Optional.empty();
        return ++detailsTicket;
    }

    /** Shows the details of the selected schematic. */
    public void detailsDone(int ticket, SchematicDetails result) {
        if (ticket != detailsTicket) {
            return;
        }
        loadingDetails = false;
        details = Optional.of(result);
        picture = 0;
    }

    /** The pictures of the selected schematic. With no picture in the details, this is the picture of the list. */
    public List<URI> pictures() {
        return details.map(d -> d.pictures().isEmpty() ? d.summary().thumbnail().stream().toList() : d.pictures())
                .orElse(List.of());
    }

    /** The index of the picture that the details show. */
    public int pictureIndex() {
        return picture;
    }

    /** Shows the next picture. The first picture follows the last picture. */
    public void nextPicture() {
        int count = pictures().size();
        picture = count == 0 ? 0 : (picture + 1) % count;
    }

    /** Shows the failure of a request of details. */
    public void detailsFailed(int ticket, SourceException.Cause cause) {
        if (ticket != detailsTicket) {
            return;
        }
        loadingDetails = false;
        message = Optional.of(new Message(cause.translationKey(), List.of(), true));
    }

    /** Tells if the player can start a download. */
    public boolean canDownload() {
        return details.isPresent() && !downloading;
    }

    /** Starts a download. */
    public void beginDownload() {
        downloading = true;
        done = 0;
        total = -1;
        conflict = false;
        message = Optional.empty();
    }

    /** Shows the progress of the download. */
    public void progress(long newDone, long newTotal) {
        done = newDone;
        total = newTotal;
    }

    /** Shows the end of a download. */
    public void downloadDone(Path file) {
        downloading = false;
        downloaded = Optional.of(file);
        message = Optional.of(new Message(DOWNLOADED, List.of(file.getFileName().toString()), false));
    }

    /** Shows the failure of a download. When the file exists, the screen asks the player what to do. */
    public void downloadFailed(DownloadError error) {
        downloading = false;
        conflict = error == DownloadError.FILE_EXISTS;
        if (conflict) {
            String name = selected.map(SchematicSummary::name).orElse("");
            message = Optional.of(new Message(FILE_EXISTS_QUESTION, List.of(name), false));
        } else {
            message = Optional.of(new Message(error.translationKey(), List.of(), true));
        }
    }

    /** Tells if the player can load the downloaded file in Forgematica. */
    public boolean canPlace() {
        return downloaded.isPresent() && !downloading;
    }

    /** Shows the result of a request to load the file in Forgematica. */
    public void placed(PlacementResult result) {
        String name = downloaded.map(p -> p.getFileName().toString()).orElse("");
        boolean error = result == PlacementResult.LOAD_FAILED || result == PlacementResult.INCOMPATIBLE;
        message = Optional.of(new Message(result.translationKey(), List.of(name), error));
    }

    /** Gives the progress of the download in percent, or -1 when the length is not known. */
    public int progressPercent() {
        if (total <= 0) {
            return -1;
        }
        return (int) Math.min(100, done * 100 / total);
    }

    /** Tells if a previous page exists. */
    public boolean hasPrevious() {
        return hasSource && !searching && page.page() > 0;
    }

    /** Tells if a next page exists. */
    public boolean hasNext() {
        return hasSource && !searching && page.hasNext(query.pageSize());
    }

    public boolean hasSource() {
        return hasSource;
    }

    public SearchQuery query() {
        return query;
    }

    public SearchPage page() {
        return page;
    }

    public boolean searching() {
        return searching;
    }

    public Optional<SchematicSummary> selected() {
        return selected;
    }

    public Optional<SchematicDetails> details() {
        return details;
    }

    public boolean loadingDetails() {
        return loadingDetails;
    }

    public boolean downloading() {
        return downloading;
    }

    public long downloadedBytes() {
        return done;
    }

    public Optional<Path> downloaded() {
        return downloaded;
    }

    /** Tells if the file exists and the screen must ask the player. */
    public boolean conflict() {
        return conflict;
    }

    public Optional<Message> message() {
        return message;
    }
}
