package io.github.nicolasgoyon.schematicbrowser.picture;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.nicolasgoyon.schematicbrowser.download.AllowedHosts;
import io.github.nicolasgoyon.schematicbrowser.download.Transport;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** The mod gets, decodes and shrinks the pictures with the safety checks. */
class PictureTest {
    private static final URI URL = URI.create("https://cdn.example.org/house.png");
    private static final AllowedHosts HOSTS = AllowedHosts.of(Set.of("example.org"));

    private final AtomicInteger requests = new AtomicInteger();

    private static byte[] image(int width, int height, int rgb, String format) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, rgb);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private Transport answer(int status, OptionalLong length, byte[] body) {
        return (uri, timeout) -> {
            requests.incrementAndGet();
            return new Transport.Response(status, length, Optional.empty(), new ByteArrayInputStream(body));
        };
    }

    @Test
    void aSmallPngKeepsItsSizeAndColor() throws IOException {
        Picture picture = PictureDecoder.decode(image(30, 20, 0x3366CC, "png"), 640, 360);
        assertEquals(30, picture.width());
        assertEquals(20, picture.height());
        assertEquals(0xFF3366CC, picture.argb(29, 19));
    }

    @Test
    void aLargePictureKeepsItsProportions() throws IOException {
        for (String format : new String[] {"png", "jpg"}) {
            Picture picture = PictureDecoder.decode(image(1920, 1080, 0xFFFFFF, format), 144, 81);
            assertEquals(144, picture.width(), format);
            assertEquals(81, picture.height(), format);
            Picture tall = PictureDecoder.decode(image(500, 2000, 0xFFFFFF, format), 640, 360);
            assertEquals(90, tall.width(), format);
            assertEquals(360, tall.height(), format);
        }
    }

    @Test
    void aVeryLongPictureKeepsOnePixelOrMore() throws IOException {
        Picture picture = PictureDecoder.decode(image(4000, 1, 0xFFFFFF, "png"), 100, 100);
        assertEquals(100, picture.width());
        assertEquals(1, picture.height());
    }

    @Test
    void theNewPixelIsTheAverage() {
        Picture picture = new Picture(2, 1, new int[] {0xFF000000, 0xFF6496C8});
        assertEquals(0xFF324B64, picture.shrinkTo(1, 1).argb(0, 0));
        assertSame(picture, picture.shrinkTo(2, 1));
    }

    @Test
    void aTransparentPixelDoesNotChangeTheColor() {
        Picture picture = new Picture(2, 1, new int[] {0x00FF0000, 0xFF0000FF});
        assertEquals(0x7F0000FF, picture.shrinkTo(1, 1).argb(0, 0));
    }

    @Test
    void badDataIsAFailure() throws IOException {
        assertThrows(IOException.class, () -> PictureDecoder.decode(new byte[] {1, 2, 3}, 10, 10));
        byte[] cut = Arrays.copyOf(image(100, 100, 0x123456, "png"), 60);
        assertThrows(IOException.class, () -> PictureDecoder.decode(cut, 10, 10));
    }

    @Test
    void aPictureWithTooManyPixelsIsAFailure() throws IOException {
        byte[] data = image(1, 1, 0, "png");
        // The width and the height are at the bytes 16 to 23 of a PNG file.
        data[17] = 1;
        data[21] = 1;
        IOException error = assertThrows(IOException.class, () -> PictureDecoder.decode(data, 10, 10));
        assertEquals("The picture is too large: 65537x65537", error.getMessage());
    }

    @Test
    void theFetcherGivesTheData() throws Exception {
        byte[] body = {1, 2, 3};
        assertArrayEquals(body, new PictureFetcher(answer(200, OptionalLong.empty(), body)).get(URL, HOSTS));
    }

    @Test
    void theFetcherRefusesAnotherHostAndHttp() {
        PictureFetcher fetcher = new PictureFetcher(answer(200, OptionalLong.empty(), new byte[1]));
        assertThrows(IOException.class, () -> fetcher.get(URI.create("https://evil.com/a.png"), HOSTS));
        assertThrows(IOException.class, () -> fetcher.get(URI.create("http://example.org/a.png"), HOSTS));
        assertEquals(0, requests.get());
    }

    @Test
    void theFetcherRefusesAnErrorAndARedirect() {
        for (int status : new int[] {302, 403, 404, 500}) {
            PictureFetcher fetcher = new PictureFetcher(answer(status, OptionalLong.empty(), new byte[1]));
            assertThrows(IOException.class, () -> fetcher.get(URL, HOSTS));
        }
    }

    @Test
    void theFetcherStopsAtTheSizeLimit() throws Exception {
        assertEquals(10, new PictureFetcher(answer(200, OptionalLong.empty(), new byte[10]), 10, () -> 0)
                .get(URL, HOSTS).length);
        assertThrows(IOException.class,
                () -> new PictureFetcher(answer(200, OptionalLong.empty(), new byte[11]), 10, () -> 0).get(URL, HOSTS));
        assertThrows(IOException.class,
                () -> new PictureFetcher(answer(200, OptionalLong.of(11), new byte[0]), 10, () -> 0).get(URL, HOSTS));
    }

    @Test
    void theFetcherStopsAtTheTimeLimit() {
        AtomicLong clock = new AtomicLong();
        PictureFetcher fetcher = new PictureFetcher(answer(200, OptionalLong.empty(), new byte[10]), 10,
                () -> clock.getAndAdd(PictureFetcher.TOTAL_TIMEOUT.toNanos() + 1));
        assertThrows(IOException.class, () -> fetcher.get(URL, HOSTS));
    }
}
