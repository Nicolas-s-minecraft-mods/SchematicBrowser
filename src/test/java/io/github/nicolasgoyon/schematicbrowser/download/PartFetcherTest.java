package io.github.nicolasgoyon.schematicbrowser.download;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.zip.Deflater;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The mod gets one structure of a pack, with the safety checks. */
class PartFetcherTest {
    private static final URI PACK = URI.create("https://cdn.example.org/pack.jar");
    private static final AllowedHosts HOSTS = AllowedHosts.of(Set.of("example.org"));

    private final Fixtures.FakeTransport transport = new Fixtures.FakeTransport();

    private static byte[] deflate(byte[] data) {
        try (Deflater deflater = new Deflater(9, true)) {
            deflater.setInput(data);
            deflater.finish();
            byte[] out = new byte[data.length + 100];
            return Arrays.copyOf(out, deflater.deflate(out));
        }
    }

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    /** Records an answer for a part and gives its URI. */
    private URI part(byte[] body, boolean compressed, String hash, int status) {
        URI uri = new FilePart(120, body.length, compressed, hash).in(PACK);
        transport.answers.put(uri, () -> new Transport.Response(
                status, OptionalLong.of(body.length), Optional.empty(), new ByteArrayInputStream(body)));
        return uri;
    }

    private DownloadError failure(URI uri) {
        return assertThrows(DownloadException.class, () -> new PartFetcher(transport).get(uri, HOSTS)).error();
    }

    @Test
    void theUriContainsThePart() {
        FilePart part = new FilePart(1_234_567, 89, true, "ab".repeat(32));
        assertEquals(Optional.of(part), FilePart.of(part.in(PACK)));
        assertEquals("bytes=1234567-1234655", part.range());
        assertEquals(Optional.empty(), FilePart.of(PACK));
        assertEquals(Optional.empty(), FilePart.of(URI.create(PACK + "#part=1,2,3")));
    }

    @Test
    void aPartWithOrWithoutCompressionGivesTheStructure() throws Exception {
        byte[] data = "a house, a house, a house, a house".getBytes(StandardCharsets.UTF_8);
        PartFetcher fetcher = new PartFetcher(transport);
        assertArrayEquals(data, fetcher.get(part(data, false, sha256(data), 206), HOSTS));
        assertArrayEquals(data, fetcher.get(part(deflate(data), true, sha256(data), 206), HOSTS));
    }

    @Test
    void anUnsafePartIsRefused() throws Exception {
        byte[] data = {1, 2, 3};
        String hash = sha256(data);
        assertEquals(DownloadError.NOT_A_SCHEMATIC, failure(part(data, false, "0".repeat(64), 206)));
        assertEquals(DownloadError.HTTP_STATUS, failure(part(data, false, hash, 200)));
        assertEquals(DownloadError.NOT_A_SCHEMATIC, failure(part(new byte[] {-1, -1, -1}, true, hash, 206)));
        assertEquals(DownloadError.TOO_LARGE,
                failure(new FilePart(0, PartFetcher.MAX_BYTES + 1, false, hash).in(PACK)));
        assertEquals(DownloadError.TOO_LARGE,
                failure(part(deflate(new byte[PartFetcher.MAX_BYTES + 1]), true, hash, 206)));
        assertEquals(DownloadError.HOST_NOT_ALLOWED,
                failure(new FilePart(0, 3, false, hash).in(URI.create("https://other.org/pack.jar"))));
    }

    @Test
    void theDownloaderWritesTheConvertedStructure(@TempDir Path root) throws Exception {
        byte[] data = {4, 5, 6};
        URI uri = part(data, false, sha256(data), 206);
        SchematicDownloader downloader = new SchematicDownloader(transport, HOSTS, 1024, structure -> {
            assertArrayEquals(data, structure);
            return Fixtures.schematic();
        }, Runnable::run);
        Path file = downloader.downloadNow(new DownloadRequest(
                uri, "modrinth", "Oak house", SchematicFormat.NBT, root, ExistingFile.STOP),
                SchematicDownloader.Progress.NONE);
        assertTrue(file.startsWith(root.resolve("modrinth")));
        assertArrayEquals(Fixtures.schematic(), Files.readAllBytes(file));
    }
}
