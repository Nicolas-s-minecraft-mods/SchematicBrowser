package io.github.nicolasgoyon.schematicbrowser.picture;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Decodes the pictures of the sources: PNG, JPEG and the other formats of Java.
 *
 * <p>The decoder reads the size first and refuses a picture that is too large. It skips pixels of a large picture
 * while it reads, to keep the use of memory low.
 */
public final class PictureDecoder {
    /** The maximum number of pixels of a picture. */
    public static final long MAX_PIXELS = 40_000_000;

    private PictureDecoder() {
    }

    /**
     * Decodes a picture and makes it small enough for a box.
     *
     * @throws IOException if the data is not a picture, or if the picture is too large
     */
    public static Picture decode(byte[] data, int maxWidth, int maxHeight) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("The format of the picture is not supported");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return read(reader, maxWidth, maxHeight).shrinkTo(maxWidth, maxHeight);
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException e) {
            // The readers of Java throw different runtime exceptions for bad data.
            throw new IOException("Bad picture", e);
        }
    }

    private static Picture read(ImageReader reader, int maxWidth, int maxHeight) throws IOException {
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if ((long) width * height > MAX_PIXELS) {
            throw new IOException("The picture is too large: " + width + "x" + height);
        }
        // Keep two pixels or more for each pixel of the result. The average of these pixels gives a smooth picture.
        int step = Math.max(1, Math.max(width / (2 * maxWidth), height / (2 * maxHeight)));
        ImageReadParam param = reader.getDefaultReadParam();
        param.setSourceSubsampling(step, step, 0, 0);
        BufferedImage image = reader.read(0, param);
        int w = image.getWidth();
        int h = image.getHeight();
        return new Picture(w, h, image.getRGB(0, 0, w, h, null, 0, w));
    }
}
