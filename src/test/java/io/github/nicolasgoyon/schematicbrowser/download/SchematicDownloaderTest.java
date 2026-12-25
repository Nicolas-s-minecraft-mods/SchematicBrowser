package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicDownloaderTest {
    private static final String FILE = "https://example.org/files/house.litematic";

    @TempDir
    Path root;

    private final Fixtures.FakeTransport transport = new Fixtures.FakeTransport();

    private SchematicDownloader downloader(long maxBytes) {
        return new SchematicDownloader(transport, AllowedHosts.of(Set.of("example.org")), maxBytes,
                data -> data, Runnable::run);
    }

    private DownloadRequest request(String uri, ExistingFile existing) {
        return new DownloadRequest(
                URI.create(uri), "test", "Big House", SchematicFormat.LITEMATIC, root, existing);
    }

    private DownloadError failure(String uri, ExistingFile existing, long maxBytes) {
        return assertThrows(DownloadException.class,
                () -> downloader(maxBytes).downloadNow(request(uri, existing), SchematicDownloader.Progress.NONE))
                .error();
    }

    private List<Path> files() throws IOException {
        Path folder = root.resolve("test");
        if (!Files.exists(folder)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.sorted().toList();
        }
    }

    @Test
    void writesTheFileInTheFolderOfTheSource() throws Exception {
        byte[] body = Fixtures.schematic();
        transport.file(FILE, body);
        List<Long> progress = new ArrayList<>();
        Path path = downloader(SchematicDownloader.DEFAULT_MAX_BYTES)
                .downloadNow(request(FILE, ExistingFile.STOP), (done, total) -> progress.add(done));
        assertEquals(root.resolve("test").resolve("Big_House.litematic").toAbsolutePath(), path);
        assertArrayEquals(body, Files.readAllBytes(path));
        assertEquals(List.of(path), files());
        assertEquals((long) body.length, progress.get(progress.size() - 1));
    }

    @Test
    void refusesAHostThatIsNotAllowed() throws Exception {
        assertEquals(DownloadError.HOST_NOT_ALLOWED,
                failure("https://evil.com/a.litematic", ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
        assertTrue(transport.requests.isEmpty());
    }

    @Test
    void checksTheHostOfEachRedirect() throws Exception {
        transport.redirect(FILE, "https://evil.com/a.litematic");
        assertEquals(DownloadError.HOST_NOT_ALLOWED,
                failure(FILE, ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
        assertEquals(List.of(URI.create(FILE)), transport.requests);
    }

    @Test
    void followsARedirectToAnAllowedHost() throws Exception {
        transport.redirect(FILE, "https://cdn.example.org/x.litematic")
                .file("https://cdn.example.org/x.litematic", Fixtures.schematic());
        Path path = downloader(SchematicDownloader.DEFAULT_MAX_BYTES)
                .downloadNow(request(FILE, ExistingFile.STOP), SchematicDownloader.Progress.NONE);
        assertTrue(Files.exists(path));
    }

    @Test
    void stopsAfterTheRedirectLimit() throws Exception {
        transport.redirect(FILE, "/1").redirect("https://example.org/1", "/2").redirect("https://example.org/2", "/3")
                .redirect("https://example.org/3", "/4");
        assertEquals(DownloadError.TOO_MANY_REDIRECTS,
                failure(FILE, ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
    }

    @Test
    void failsOnAnHttpError() throws Exception {
        transport.status(FILE, 404);
        assertEquals(DownloadError.HTTP_STATUS, failure(FILE, ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
        assertEquals(List.of(), files());
    }

    @Test
    void refusesAFileLargerThanTheLimit() throws Exception {
        byte[] body = Fixtures.schematic();
        transport.file(FILE, body);
        assertEquals(DownloadError.TOO_LARGE, failure(FILE, ExistingFile.STOP, body.length - 1));
    }

    @Test
    void countsTheBytesWhenTheServerGivesNoLength() throws Exception {
        byte[] body = Fixtures.schematic();
        transport.fileWithNoLength(FILE, body);
        assertEquals(DownloadError.TOO_LARGE, failure(FILE, ExistingFile.STOP, body.length - 1));
        assertEquals(List.of(), files());
    }

    @Test
    void refusesAFileThatIsNotASchematic() throws Exception {
        transport.file(FILE, "<html>Not found</html>".getBytes(StandardCharsets.UTF_8));
        assertEquals(DownloadError.NOT_A_SCHEMATIC,
                failure(FILE, ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
        assertEquals(List.of(), files());
    }

    @Test
    void doesNotReplaceAFileWithNoChoice() throws Exception {
        Path existing = SchematicFolders.target(root, "test", "Big House", SchematicFormat.LITEMATIC);
        Files.createDirectories(existing.getParent());
        Files.writeString(existing, "old");
        transport.file(FILE, Fixtures.schematic());
        assertEquals(DownloadError.FILE_EXISTS, failure(FILE, ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
        assertEquals("old", Files.readString(existing));
        assertTrue(transport.requests.isEmpty());
    }

    @Test
    void keepsBothFiles() throws Exception {
        Path existing = SchematicFolders.target(root, "test", "Big House", SchematicFormat.LITEMATIC);
        Files.createDirectories(existing.getParent());
        Files.writeString(existing, "old");
        transport.file(FILE, Fixtures.schematic());
        Path path = downloader(SchematicDownloader.DEFAULT_MAX_BYTES)
                .downloadNow(request(FILE, ExistingFile.KEEP_BOTH), SchematicDownloader.Progress.NONE);
        assertEquals("Big_House_2.litematic", path.getFileName().toString());
        assertEquals("old", Files.readString(existing));
    }

    @Test
    void replacesTheFileWhenThePlayerSelectsIt() throws Exception {
        Path existing = SchematicFolders.target(root, "test", "Big House", SchematicFormat.LITEMATIC);
        Files.createDirectories(existing.getParent());
        Files.writeString(existing, "old");
        byte[] body = Fixtures.schematic();
        transport.file(FILE, body);
        Path path = downloader(SchematicDownloader.DEFAULT_MAX_BYTES)
                .downloadNow(request(FILE, ExistingFile.REPLACE), SchematicDownloader.Progress.NONE);
        assertEquals(existing.toAbsolutePath(), path);
        assertArrayEquals(body, Files.readAllBytes(path));
    }

    @Test
    void refusesAnUnsafeSourceId() {
        DownloadRequest bad = new DownloadRequest(
                URI.create(FILE), "../x", "a", SchematicFormat.LITEMATIC, root, ExistingFile.STOP);
        DownloadException e = assertThrows(DownloadException.class,
                () -> downloader(SchematicDownloader.DEFAULT_MAX_BYTES).downloadNow(bad, SchematicDownloader.Progress.NONE));
        assertEquals(DownloadError.BAD_TARGET, e.error());
    }

    @Test
    void stopsWhenTheDownloadTakesTooMuchTime() throws Exception {
        transport.file(FILE, Fixtures.schematic());
        AtomicLong clock = new AtomicLong();
        SchematicDownloader slow = new SchematicDownloader(
                transport, AllowedHosts.of(Set.of("example.org")), SchematicDownloader.DEFAULT_MAX_BYTES,
                data -> data, Runnable::run, () -> clock.getAndAdd(SchematicDownloader.TOTAL_TIMEOUT.toNanos() + 1));
        DownloadException e = assertThrows(DownloadException.class,
                () -> slow.downloadNow(request(FILE, ExistingFile.STOP), SchematicDownloader.Progress.NONE));
        assertEquals(DownloadError.TIMEOUT, e.error());
        assertFalse(Files.exists(root.resolve("test").resolve("Big_House.litematic")));
    }

    @Test
    void failsTheFutureWithTheCause() {
        transport.status(FILE, 500);
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> downloader(SchematicDownloader.DEFAULT_MAX_BYTES)
                        .download(request(FILE, ExistingFile.STOP), SchematicDownloader.Progress.NONE).get());
        assertEquals(DownloadError.HTTP_STATUS, assertInstanceOf(DownloadException.class, e.getCause()).error());
    }

    @Test
    void networkErrorIsACause() {
        assertEquals(DownloadError.NETWORK,
                failure("https://example.org/missing", ExistingFile.STOP, SchematicDownloader.DEFAULT_MAX_BYTES));
    }
}
