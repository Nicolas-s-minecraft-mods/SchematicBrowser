package io.github.nicolasgoyon.schematicbrowser.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;

class JsonFetcherTest {
    private static final URI SEARCH = URI.create("https://api.example.org/search?q=house");

    private final List<URI> requests = new ArrayList<>();

    private static byte[] fixture(String name) throws IOException {
        try (InputStream in = JsonFetcherTest.class.getResourceAsStream("/fixtures/" + name)) {
            return in.readAllBytes();
        }
    }

    private JsonFetcher fetcher(int status, byte[] body, long maxBytes) {
        Transport transport = (uri, timeout) -> {
            requests.add(uri);
            return new Transport.Response(status, OptionalLong.empty(), Optional.empty(), new ByteArrayInputStream(body));
        };
        return new JsonFetcher(transport, AllowedHosts.of(Set.of("example.org")), maxBytes);
    }

    private SourceException.Cause failure(JsonFetcher fetcher, URI uri) {
        return assertThrows(SourceException.class, () -> fetcher.get(uri)).reason();
    }

    @Test
    void parsesARecordedAnswer() throws Exception {
        JsonObject page = fetcher(200, fixture("search.json"), JsonFetcher.DEFAULT_MAX_BYTES).get(SEARCH)
                .getAsJsonObject();
        assertEquals(2, page.getAsJsonArray("items").size());
        assertEquals("Oak House", page.getAsJsonArray("items").get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    void refusesAHostThatIsNotAllowed() {
        assertEquals(SourceException.Cause.REFUSED,
                failure(fetcher(200, new byte[0], 10), URI.create("https://evil.com/search")));
        assertTrue(requests.isEmpty());
    }

    @Test
    void givesTheCauseOfAnHttpError() {
        assertEquals(SourceException.Cause.NOT_FOUND, failure(fetcher(404, new byte[0], 10), SEARCH));
        assertEquals(SourceException.Cause.REFUSED, failure(fetcher(429, new byte[0], 10), SEARCH));
    }

    @Test
    void refusesAnAnswerLargerThanTheLimit() throws Exception {
        byte[] body = fixture("search.json");
        assertEquals(SourceException.Cause.BAD_ANSWER, failure(fetcher(200, body, body.length - 1), SEARCH));
    }

    @Test
    void refusesAnAnswerThatIsNotJson() {
        byte[] body = "<html>{".getBytes(StandardCharsets.UTF_8);
        assertEquals(SourceException.Cause.BAD_ANSWER, failure(fetcher(200, body, 100), SEARCH));
    }

    @Test
    void aTimeoutIsANetworkError() {
        Transport slow = (uri, timeout) -> {
            throw new HttpTimeoutException("timeout");
        };
        JsonFetcher fetcher = new JsonFetcher(slow, AllowedHosts.of(Set.of("example.org")), 10);
        assertEquals(SourceException.Cause.NETWORK, failure(fetcher, SEARCH));
    }
}
