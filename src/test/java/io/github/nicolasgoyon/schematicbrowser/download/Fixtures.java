package io.github.nicolasgoyon.schematicbrowser.download;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;
import java.util.zip.GZIPOutputStream;

/** Recorded answers for the download tests. No test uses the network. */
final class Fixtures {
    private Fixtures() {
    }

    /** A small schematic file: GZIP with an empty NBT compound tag that has an empty name. */
    static byte[] schematic() {
        return gzip(new byte[] {0x0a, 0x00, 0x00, 0x00});
    }

    static byte[] gzip(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** A transport that gives recorded answers and records the requested URIs. */
    static final class FakeTransport implements Transport {
        final Map<URI, Supplier<Response>> answers = new HashMap<>();
        final List<URI> requests = new ArrayList<>();

        FakeTransport file(String uri, byte[] body) {
            answers.put(URI.create(uri), () -> new Response(
                    200, OptionalLong.of(body.length), Optional.empty(), new ByteArrayInputStream(body)));
            return this;
        }

        FakeTransport fileWithNoLength(String uri, byte[] body) {
            answers.put(URI.create(uri), () -> new Response(
                    200, OptionalLong.empty(), Optional.empty(), new ByteArrayInputStream(body)));
            return this;
        }

        FakeTransport redirect(String uri, String location) {
            answers.put(URI.create(uri), () -> new Response(
                    302, OptionalLong.of(0), Optional.of(location), new ByteArrayInputStream(new byte[0])));
            return this;
        }

        FakeTransport status(String uri, int status) {
            answers.put(URI.create(uri), () -> new Response(
                    status, OptionalLong.of(0), Optional.empty(), new ByteArrayInputStream(new byte[0])));
            return this;
        }

        @Override
        public Response get(URI uri, Duration timeout) throws IOException {
            requests.add(uri);
            Supplier<Response> answer = answers.get(uri);
            if (answer == null) {
                throw new IOException("No recorded answer for " + uri);
            }
            return answer.get();
        }
    }
}
