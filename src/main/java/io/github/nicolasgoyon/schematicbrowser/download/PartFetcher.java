package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * Gets a {@link FilePart}, with the safety checks: HTTPS, an allowed host, a time limit, size limits and the hash of
 * the structure. The fetcher does not follow the redirects.
 */
public final class PartFetcher {
    /** The size limit of a part and of a structure: 4 MiB. */
    public static final int MAX_BYTES = 4 * 1024 * 1024;

    /** The maximum time to the headers of an answer. */
    public static final Duration TIMEOUT = Duration.ofSeconds(15);

    private static final int PARTIAL_CONTENT = 206;

    private final Transport transport;

    public PartFetcher(Transport transport) {
        this.transport = transport;
    }

    /** Gets the structure at a URI with a part. Do not call this method on the render thread. */
    public byte[] get(URI uri, AllowedHosts allowedHosts) throws DownloadException {
        FilePart part = FilePart.of(uri).orElseThrow(
                () -> new DownloadException(DownloadError.NOT_A_SCHEMATIC, "No part in the URI: " + uri));
        if (!allowedHosts.allows(uri)) {
            throw new DownloadException(DownloadError.HOST_NOT_ALLOWED, "Host not allowed: " + uri.getHost());
        }
        if (part.length() > MAX_BYTES) {
            throw new DownloadException(DownloadError.TOO_LARGE, "Part length " + part.length());
        }
        byte[] data = structure(part, read(uri, part));
        if (!part.sha256().equals(sha256(data))) {
            throw new DownloadException(DownloadError.NOT_A_SCHEMATIC, "Bad hash: " + uri);
        }
        return data;
    }

    private byte[] read(URI uri, FilePart part) throws DownloadException {
        try (Transport.Response answer = transport.get(uri, TIMEOUT)) {
            if (answer.status() != PARTIAL_CONTENT) {
                throw new DownloadException(DownloadError.HTTP_STATUS, "HTTP status " + answer.status());
            }
            return answer.body().readNBytes(part.length());
        } catch (HttpTimeoutException e) {
            throw new DownloadException(DownloadError.TIMEOUT, "Timeout: " + uri, e);
        } catch (IOException e) {
            throw new DownloadException(DownloadError.NETWORK, "Network error: " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DownloadException(DownloadError.NETWORK, "Interrupted: " + uri, e);
        }
    }

    private static byte[] structure(FilePart part, byte[] body) throws DownloadException {
        if (!part.compressed()) {
            return body;
        }
        try (Inflater inflater = new Inflater(true);
                InputStream in = new InflaterInputStream(new ByteArrayInputStream(body), inflater)) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) {
                throw new DownloadException(DownloadError.TOO_LARGE, "The structure is too large");
            }
            return data;
        } catch (IOException e) {
            throw new DownloadException(DownloadError.NOT_A_SCHEMATIC, "Bad compression", e);
        }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Java has no SHA-256", e);
        }
    }
}
