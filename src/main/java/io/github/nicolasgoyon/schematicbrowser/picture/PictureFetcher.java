package io.github.nicolasgoyon.schematicbrowser.picture;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Gets the data of a picture, with the safety checks: HTTPS, an allowed host, a time limit and a size limit. The
 * fetcher does not follow the redirects.
 */
public final class PictureFetcher {
    /** The default size limit of a picture: 8 MiB. */
    public static final int DEFAULT_MAX_BYTES = 8 * 1024 * 1024;

    /** The maximum time to the headers of an answer. */
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    /** The maximum time for a full picture. */
    public static final Duration TOTAL_TIMEOUT = Duration.ofSeconds(30);

    private static final int BUFFER_BYTES = 16 * 1024;

    private final Transport transport;
    private final int maxBytes;
    private final LongSupplier nanoClock;

    public PictureFetcher(Transport transport) {
        this(transport, DEFAULT_MAX_BYTES, System::nanoTime);
    }

    PictureFetcher(Transport transport, int maxBytes, LongSupplier nanoClock) {
        this.transport = transport;
        this.maxBytes = maxBytes;
        this.nanoClock = nanoClock;
    }

    /** Gets the data of a picture. Do not call this method on the render thread. */
    public byte[] get(URI uri, AllowedHosts allowedHosts) throws IOException, InterruptedException {
        if (!allowedHosts.allows(uri)) {
            throw new IOException("Host not allowed: " + uri.getHost());
        }
        long deadline = nanoClock.getAsLong() + TOTAL_TIMEOUT.toNanos();
        try (Transport.Response answer = transport.get(uri, REQUEST_TIMEOUT)) {
            if (answer.status() != 200) {
                throw new IOException("HTTP status " + answer.status());
            }
            if (answer.contentLength().orElse(0) > maxBytes) {
                throw new IOException("The picture is too large");
            }
            return read(answer.body(), deadline);
        }
    }

    private byte[] read(InputStream body, long deadline) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_BYTES];
        for (int read = body.read(buffer); read >= 0; read = body.read(buffer)) {
            data.write(buffer, 0, read);
            if (data.size() > maxBytes) {
                throw new IOException("The picture is too large");
            }
            if (nanoClock.getAsLong() - deadline > 0) {
                throw new IOException("The picture takes too much time");
            }
        }
        return data.toByteArray();
    }
}
