package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.OptionalLong;

/** A {@link Transport} that uses the Java HTTP client. It does not follow the redirects. */
public final class HttpTransport implements Transport {
    /** The maximum time to open a connection. */
    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient client;
    private final String userAgent;

    public HttpTransport(String userAgent) {
        this.client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.userAgent = userAgent;
    }

    @Override
    public Response get(URI uri, Duration timeout) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("User-Agent", userAgent)
                .GET();
        FilePart.of(uri).ifPresent(part -> request.header("Range", part.range()));
        HttpResponse<InputStream> answer = client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        OptionalLong length = answer.headers().firstValueAsLong("Content-Length");
        return new Response(answer.statusCode(), length, answer.headers().firstValue("Location"), answer.body());
    }
}
