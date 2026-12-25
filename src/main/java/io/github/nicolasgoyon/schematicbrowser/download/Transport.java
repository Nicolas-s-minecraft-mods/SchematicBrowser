package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Sends a GET request and gives the answer. The transport does not follow the redirects.
 *
 * <p>For a URI with a {@link FilePart}, the request asks for the bytes of the part only.
 *
 * <p>{@link HttpTransport} uses the network. The tests use a transport with recorded answers.
 */
public interface Transport {
    /**
     * Sends a GET request.
     *
     * @param timeout the maximum time to the headers of the answer
     */
    Response get(URI uri, Duration timeout) throws IOException, InterruptedException;

    /**
     * An answer of the server.
     *
     * @param status the HTTP status
     * @param contentLength the length of the body, when the server gives it
     * @param location the target of a redirect, when the server gives it
     * @param body the body. The caller closes it.
     */
    record Response(int status, OptionalLong contentLength, Optional<String> location, InputStream body)
            implements Closeable {
        @Override
        public void close() throws IOException {
            body.close();
        }
    }
}
