package io.github.nicolasgoyon.schematicbrowser.source;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Gets a JSON document from a source, with the safety checks: HTTPS, an allowed host, a time limit and a size limit.
 * The fetcher does not follow the redirects.
 */
public final class JsonFetcher {
    /** The default size limit of an answer: 2 MiB. */
    public static final long DEFAULT_MAX_BYTES = 2L * 1024 * 1024;

    /** The maximum time to the headers of an answer. */
    public static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final Transport transport;
    private final AllowedHosts allowedHosts;
    private final long maxBytes;

    public JsonFetcher(Transport transport, AllowedHosts allowedHosts, long maxBytes) {
        this.transport = transport;
        this.allowedHosts = allowedHosts;
        this.maxBytes = maxBytes;
    }

    /** Gets and parses the JSON document at a URI. */
    public JsonElement get(URI uri) throws SourceException {
        if (!allowedHosts.allows(uri)) {
            throw new SourceException(SourceException.Cause.REFUSED, "Host not allowed: " + uri.getHost());
        }
        try (Transport.Response answer = transport.get(uri, TIMEOUT)) {
            int status = answer.status();
            if (status == 404) {
                throw new SourceException(SourceException.Cause.NOT_FOUND, "HTTP status 404");
            }
            if (status < 200 || status >= 300) {
                throw new SourceException(SourceException.Cause.REFUSED, "HTTP status " + status);
            }
            if (answer.contentLength().orElse(0) > maxBytes) {
                throw new SourceException(SourceException.Cause.BAD_ANSWER, "Answer is too large");
            }
            byte[] body = readLimited(answer.body());
            return JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new SourceException(SourceException.Cause.NETWORK, "Timeout: " + uri, e);
        } catch (IOException e) {
            throw new SourceException(SourceException.Cause.NETWORK, "Network error: " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceException(SourceException.Cause.NETWORK, "Interrupted: " + uri, e);
        } catch (JsonParseException e) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "Bad JSON: " + uri, e);
        }
    }

    private byte[] readLimited(InputStream body) throws IOException, SourceException {
        byte[] data = body.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
        if (data.length > maxBytes) {
            throw new SourceException(SourceException.Cause.BAD_ANSWER, "Answer is too large");
        }
        return data;
    }
}
