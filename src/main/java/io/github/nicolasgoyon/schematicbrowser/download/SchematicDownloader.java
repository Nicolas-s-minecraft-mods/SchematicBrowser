package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

/**
 * Downloads a schematic to the schematics folder, with the safety checks.
 *
 * <p>The checks are: HTTPS and an allowed host (also for each redirect), a size limit, a schematic content (GZIP
 * with an NBT compound tag), a safe file name in the folder of the source, and no replacement with no choice of the
 * player. The downloader writes a temporary file first, then moves it to its name. A failed download leaves no file.
 *
 * <p>{@link #download} runs on the executor, never on the render thread.
 */
public final class SchematicDownloader {
    /** The default size limit: 16 MiB. */
    public static final long DEFAULT_MAX_BYTES = 16L * 1024 * 1024;

    /** The maximum time to the headers of each answer. */
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    /** The maximum time for the full download. */
    public static final Duration TOTAL_TIMEOUT = Duration.ofMinutes(2);

    /** The maximum number of redirects. */
    public static final int MAX_REDIRECTS = 3;

    private static final int HEAD_BYTES = 512;
    private static final int BUFFER_BYTES = 8192;

    private final Transport transport;
    private final AllowedHosts allowedHosts;
    private final long maxBytes;
    private final StructureConverter converter;
    private final Executor executor;
    private final LongSupplier nanoClock;

    /**
     * Makes a downloader.
     *
     * @param converter converts the structures that come from the file of a pack
     */
    public SchematicDownloader(
            Transport transport, AllowedHosts allowedHosts, long maxBytes, StructureConverter converter,
            Executor executor) {
        this(transport, allowedHosts, maxBytes, converter, executor, System::nanoTime);
    }

    SchematicDownloader(
            Transport transport, AllowedHosts allowedHosts, long maxBytes, StructureConverter converter,
            Executor executor, LongSupplier nanoClock) {
        this.transport = transport;
        this.allowedHosts = allowedHosts;
        this.maxBytes = maxBytes;
        this.converter = converter;
        this.executor = executor;
        this.nanoClock = nanoClock;
    }

    /** Changes a structure of a pack into a file for the player. */
    @FunctionalInterface
    public interface StructureConverter {
        /** Gives the content of the file. It throws {@link IOException} for bad data. */
        byte[] convert(byte[] structure) throws IOException;
    }

    /** Receives the progress of a download. */
    @FunctionalInterface
    public interface Progress {
        /**
         * Gives the progress.
         *
         * @param done the number of bytes that the downloader has read
         * @param total the length of the file, or -1 when the server does not give it
         */
        void update(long done, long total);

        /** A progress that does nothing. */
        Progress NONE = (done, total) -> { };
    }

    /**
     * Downloads the file on the executor.
     *
     * @return the path of the written file. On a failure, the future fails with a {@link DownloadException}.
     */
    public CompletableFuture<Path> download(DownloadRequest request, Progress progress) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return downloadNow(request, progress);
            } catch (DownloadException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    /** Downloads the file on the current thread. Do not call this method on the render thread. */
    public Path downloadNow(DownloadRequest request, Progress progress) throws DownloadException {
        long deadline = nanoClock.getAsLong() + TOTAL_TIMEOUT.toNanos();
        Path target = SchematicFolders.target(
                request.schematicsRoot(), request.sourceId(), request.name(), request.format());
        if (Files.exists(target)) {
            switch (request.existingFile()) {
                case STOP -> throw new DownloadException(DownloadError.FILE_EXISTS, "File exists: " + target);
                case KEEP_BOTH -> target = SchematicFolders.freePath(target);
                case REPLACE -> { }
            }
        }
        Path folder = target.getParent();
        Path part = folder.resolve("." + target.getFileName() + ".part");
        try {
            Files.createDirectories(folder);
            if (FilePart.of(request.uri()).isPresent()) {
                Files.write(part, structure(request.uri()));
            } else {
                fetch(request.uri(), part, progress, deadline);
            }
            checkContent(part);
            move(part, target);
            return target;
        } catch (IOException e) {
            throw new DownloadException(DownloadError.WRITE, "Cannot write " + target, e);
        } finally {
            deleteQuietly(part);
        }
    }

    private byte[] structure(URI uri) throws DownloadException {
        byte[] data = new PartFetcher(transport).get(uri, allowedHosts);
        try {
            return converter.convert(data);
        } catch (IOException e) {
            throw new DownloadException(DownloadError.NOT_A_SCHEMATIC, "Bad structure: " + uri, e);
        }
    }

    private void fetch(URI start, Path part, Progress progress, long deadline) throws DownloadException, IOException {
        URI uri = start;
        for (int redirects = 0; ; redirects++) {
            if (!allowedHosts.allows(uri)) {
                throw new DownloadException(DownloadError.HOST_NOT_ALLOWED, "Host not allowed: " + uri.getHost());
            }
            try (Transport.Response answer = send(uri)) {
                int status = answer.status();
                if (status >= 300 && status < 400 && answer.location().isPresent()) {
                    if (redirects >= MAX_REDIRECTS) {
                        throw new DownloadException(DownloadError.TOO_MANY_REDIRECTS, "Too many redirects");
                    }
                    uri = resolve(uri, answer.location().get());
                    continue;
                }
                if (status < 200 || status >= 300) {
                    throw new DownloadException(DownloadError.HTTP_STATUS, "HTTP status " + status);
                }
                long total = answer.contentLength().orElse(-1);
                if (total > maxBytes) {
                    throw new DownloadException(DownloadError.TOO_LARGE, "File length " + total);
                }
                copy(answer.body(), part, total, progress, deadline);
                return;
            }
        }
    }

    private Transport.Response send(URI uri) throws DownloadException {
        try {
            return transport.get(uri, REQUEST_TIMEOUT);
        } catch (HttpTimeoutException e) {
            throw new DownloadException(DownloadError.TIMEOUT, "Timeout: " + uri, e);
        } catch (IOException e) {
            throw new DownloadException(DownloadError.NETWORK, "Network error: " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DownloadException(DownloadError.NETWORK, "Interrupted: " + uri, e);
        }
    }

    private static URI resolve(URI base, String location) throws DownloadException {
        try {
            return base.resolve(location);
        } catch (IllegalArgumentException e) {
            throw new DownloadException(DownloadError.HOST_NOT_ALLOWED, "Bad redirect: " + location, e);
        }
    }

    private void copy(InputStream body, Path part, long total, Progress progress, long deadline)
            throws DownloadException, IOException {
        byte[] buffer = new byte[BUFFER_BYTES];
        long done = 0;
        try (OutputStream out = Files.newOutputStream(part)) {
            while (true) {
                int read;
                try {
                    read = body.read(buffer);
                } catch (IOException e) {
                    throw new DownloadException(DownloadError.NETWORK, "Network error while reading", e);
                }
                if (read < 0) {
                    break;
                }
                done += read;
                if (done > maxBytes) {
                    throw new DownloadException(DownloadError.TOO_LARGE, "File is larger than " + maxBytes);
                }
                if (nanoClock.getAsLong() - deadline > 0) {
                    throw new DownloadException(DownloadError.TIMEOUT, "Download takes too much time");
                }
                out.write(buffer, 0, read);
                progress.update(done, total);
            }
        }
    }

    private static void checkContent(Path part) throws DownloadException, IOException {
        byte[] head;
        try (InputStream in = Files.newInputStream(part)) {
            head = in.readNBytes(HEAD_BYTES);
        }
        if (!SchematicFormat.hasSchematicContent(head)) {
            throw new DownloadException(DownloadError.NOT_A_SCHEMATIC, "The file is not a schematic");
        }
    }

    private static void move(Path part, Path target) throws IOException {
        try {
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            // The temporary file stays. The next download with the same name replaces it.
        }
    }
}
